package com.dsh.giteelite.feature.auth

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.readClipboardText
import com.dsh.giteelite.core.ui.rememberAppHaptics
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(vm: AppViewModel, initialMessage: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    var token by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(initialMessage) }
    var guideExpanded by rememberSaveable { mutableStateOf(false) }
    var oauthExpanded by rememberSaveable { mutableStateOf(false) }
    var oauthClientId by rememberSaveable { mutableStateOf(vm.settings.value.oauthClientId) }
    var oauthSecret by rememberSaveable { mutableStateOf(vm.oauthSecret()) }
    var oauthMessage by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 品牌区（自绘图标，不使用 Gitee 官方 Logo）
            Box(
                Modifier.size(68.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Code, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(36.dp))
            }
            if (vm.addAccountMode) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.cancelAddAccount() }, enabled = !loading) { Text("← 返回") }
                    Spacer(Modifier.weight(1f))
                    Text("添加账号", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Gitee 轻览", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("GiteeLite", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "原生 Gitee 开源项目浏览与协作客户端",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))

            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("使用私人令牌登录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it.trim(); if (error != null) error = null },
                        label = { Text("Gitee 私人令牌") },
                        placeholder = { Text("粘贴或输入令牌") },
                        singleLine = true,
                        enabled = !loading,
                        isError = error != null,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showToken = !showToken }) { Text(if (showToken) "隐藏" else "显示") }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(error ?: "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                val text = context.readClipboardText()
                                if (text.isNotBlank()) {
                                    token = text
                                    error = null
                                    haptics.tick()
                                } else {
                                    error = "剪贴板为空"
                                    haptics.reject()
                                }
                            },
                            enabled = !loading,
                            modifier = Modifier.weight(1f),
                        ) { Text("粘贴") }
                        Button(
                            onClick = {
                                if (loading) return@Button
                                loading = true
                                error = null
                                scope.launch {
                                    val err = vm.login(token)
                                    loading = false
                                    if (err != null) {
                                        error = err
                                        haptics.reject()
                                    } else {
                                        haptics.confirm()
                                    }
                                }
                            },
                            enabled = !loading && token.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (loading) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("校验中…")
                            } else Text("登录")
                        }
                    }
                    TextButton(
                        onClick = { context.openInBrowser("https://gitee.com/profile/personal_access_tokens") },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("去 Gitee 生成令牌 ↗") }
                }
            }

            Spacer(Modifier.height(14.dp))

            // OAuth 登录（可选；需自行在 Gitee 创建 OAuth 应用）
            OutlinedCard(Modifier.fillMaxWidth().animateContentSize()) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { oauthExpanded = !oauthExpanded; haptics.tick() }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("使用 OAuth 登录（可选）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (oauthExpanded) "收起" else "展开", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    if (oauthExpanded) {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "在 gitee.com/oauth/applications 创建应用，回调地址填 giteelite://oauth/callback。授权在 Gitee 官方网页完成，支持 2FA / Passkey。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = oauthClientId,
                                onValueChange = { oauthClientId = it; oauthMessage = null },
                                label = { Text("OAuth Client ID") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = oauthSecret,
                                onValueChange = { oauthSecret = it; oauthMessage = null },
                                label = { Text("OAuth Client Secret") },
                                singleLine = true,
                                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (oauthMessage != null) {
                                Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = RoundedCornerShape(10.dp)) {
                                    Text(oauthMessage ?: "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    vm.saveOAuthConfig(oauthClientId, oauthSecret)
                                    val url = vm.buildOAuthUrl()
                                    if (url == null) {
                                        oauthMessage = "请先填写 OAuth Client ID"
                                        haptics.reject()
                                    } else {
                                        context.openInBrowser(url)
                                        oauthMessage = "已打开 Gitee 授权页，授权完成后返回本应用"
                                        haptics.confirm()
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("保存并使用 OAuth 授权") }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 折叠的获取令牌指引
            OutlinedCard(Modifier.fillMaxWidth().animateContentSize()) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { guideExpanded = !guideExpanded; haptics.tick() }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("如何获取令牌", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (guideExpanded) "收起" else "展开", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    if (guideExpanded) {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStep(1, "打开 gitee.com 并登录，进入「设置 → 安全设置 → 私人令牌」。")
                            GuideStep(2, "新建令牌，勾选 user_info、projects；如需查看私有仓库的 Issue/PR，再勾选 issues、pull_requests。")
                            GuideStep(3, "复制生成的令牌，回到本页粘贴并登录。")
                            GuideStep(4, "通知接口使用同一令牌；若通知页提示无权限，请重新生成包含上述权限的令牌。")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(AppIcons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp).padding(top = 1.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "令牌只保存在本机（Android Keystore 加密），只用于访问 gitee.com 接口。请勿把令牌发送到聊天或公开场合。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "非官方客户端 · 与 Gitee/开源中国无关联 · 数据来自 Gitee 开放 API",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GuideStep(n: Int, text: String) {
    Row {
        Box(
            Modifier.size(20.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(n.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}
