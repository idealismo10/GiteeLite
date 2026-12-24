package com.dsh.giteelite.feature.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.launch

@Composable
fun NewIssueScreen(vm: AppViewModel, owner: String, repo: String) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar("新建 Issue · $owner/$repo", onBack = { vm.back() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text("标题") },
                singleLine = true,
                enabled = !submitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it; error = null },
                label = { Text("描述（支持 Markdown）") },
                minLines = 8,
                enabled = !submitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (error != null) {
                Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    if (submitting) return@Button
                    val t = title.trim()
                    if (t.isBlank()) {
                        error = "请填写标题"
                        haptics.reject()
                        return@Button
                    }
                    submitting = true
                    scope.launch {
                        try {
                            val created = vm.repo.createIssue(owner, repo, t, body)
                            haptics.confirm()
                            vm.back()
                            val number = created?.number.orEmpty()
                            if (number.isNotBlank()) {
                                vm.navigate(Screen.IssueDetail(owner, repo, number))
                            } else {
                                snackbar.showSnackbar("Issue 已创建")
                            }
                        } catch (e: ApiException) {
                            error = "创建失败：${e.userMessage}"
                            haptics.reject()
                        } catch (e: Exception) {
                            error = "创建失败：${e.message ?: "请稍后重试"}"
                            haptics.reject()
                        } finally {
                            submitting = false
                        }
                    }
                },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (submitting) "提交中…" else "创建 Issue")
            }
            Text(
                "将调用 Gitee API 在当前仓库创建 Issue；当前账号需要具备该仓库的写入权限。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun NewPullScreen(vm: AppViewModel, owner: String, repo: String) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var title by rememberSaveable { mutableStateOf("") }
    var head by rememberSaveable { mutableStateOf("") }
    var base by rememberSaveable { mutableStateOf("master") }
    var body by rememberSaveable { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(owner, repo) {
        runCatching { vm.repo.repo(owner, repo).value.defaultBranch }
            .getOrNull()?.takeIf { it.isNotBlank() }?.let { base = it }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar("新建 Pull Request · $owner/$repo", onBack = { vm.back() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text("标题") },
                singleLine = true,
                enabled = !submitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = head,
                onValueChange = { head = it; error = null },
                label = { Text("源分支 head（如 feature/xxx 或 user:branch）") },
                singleLine = true,
                enabled = !submitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = base,
                onValueChange = { base = it; error = null },
                label = { Text("目标分支 base（默认分支）") },
                singleLine = true,
                enabled = !submitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it; error = null },
                label = { Text("描述（支持 Markdown）") },
                minLines = 6,
                enabled = !submitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (error != null) {
                Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    if (submitting) return@Button
                    if (title.trim().isBlank() || head.trim().isBlank() || base.trim().isBlank()) {
                        error = "请填写标题、源分支和目标分支"
                        haptics.reject()
                        return@Button
                    }
                    submitting = true
                    scope.launch {
                        try {
                            val created = vm.repo.createPull(owner, repo, title, head, base, body)
                            haptics.confirm()
                            vm.back()
                            val number = created?.number ?: 0
                            if (number > 0) {
                                vm.navigate(Screen.PullDetail(owner, repo, number))
                            } else {
                                snackbar.showSnackbar("Pull Request 已创建")
                            }
                        } catch (e: ApiException) {
                            error = "创建失败：${e.userMessage}"
                            haptics.reject()
                        } catch (e: Exception) {
                            error = "创建失败：${e.message ?: "请稍后重试"}"
                            haptics.reject()
                        } finally {
                            submitting = false
                        }
                    }
                },
                enabled = !submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (submitting) "提交中…" else "创建 Pull Request")
            }
            Text(
                "源分支需已推送到仓库或你的 Fork（格式 user:branch）；当前账号需要具备创建 PR 的权限。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
