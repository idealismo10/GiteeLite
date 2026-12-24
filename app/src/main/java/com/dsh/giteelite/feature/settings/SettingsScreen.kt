package com.dsh.giteelite.feature.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.BuildConfig
import com.dsh.giteelite.core.data.ThemeMode
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.ImageLoader
import com.dsh.giteelite.core.ui.LocalCodeFontSize
import com.dsh.giteelite.core.ui.formatBytes
import com.dsh.giteelite.core.ui.rememberAppHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var cacheSize by remember { mutableStateOf<Long?>(null) }
    var cacheTick by remember { mutableStateOf(0) }
    var showLogout by remember { mutableStateOf(false) }
    var clearCacheOnLogout by remember { mutableStateOf(false) }
    var clearHistoryOnLogout by remember { mutableStateOf(false) }
    var validating by remember { mutableStateOf(false) }

    LaunchedEffect(cacheTick) {
        cacheSize = withContext(Dispatchers.IO) { vm.store.cacheSizeBytes() }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar(title = "设置", onBack = { vm.back() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SettingsGroupTitle("外观") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text("主题模式", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        Column(Modifier.selectableGroup()) {
                            ThemeMode.entries.forEach { mode ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .selectable(
                                            selected = settings.themeMode == mode,
                                            onClick = { haptics.tick(); vm.store.setThemeMode(mode) },
                                            role = Role.RadioButton,
                                        )
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = settings.themeMode == mode, onClick = null)
                                    Text(mode.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
                                }
                            }
                        }
                        SettingsDivider()
                        val dynamicEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        SettingsRow(
                            title = "动态取色（Material You）",
                            subtitle = if (dynamicEnabled) "跟随系统壁纸取色；关闭后使用 Gitee 红品牌主题" else "需要 Android 12 及以上，当前回退品牌主题",
                            onClick = if (dynamicEnabled) ({
                                val next = !settings.dynamicColor
                                vm.store.setDynamicColor(next)
                                haptics.toggle(next)
                            }) else null,
                            trailing = {
                                Switch(
                                    checked = settings.dynamicColor && dynamicEnabled,
                                    onCheckedChange = { vm.store.setDynamicColor(it); haptics.toggle(it) },
                                    enabled = dynamicEnabled,
                                )
                            },
                        )
                        SettingsDivider()
                        SettingsRow(
                            title = "触感反馈",
                            subtitle = "切换 Tab、收藏、标已读、下拉刷新等操作使用系统触感反馈（遵循系统振动设置，无需额外权限）",
                            onClick = {
                                val next = !settings.hapticsEnabled
                                vm.store.setHapticsEnabled(next)
                                if (!next) haptics.tick()
                            },
                            trailing = {
                                Switch(
                                    checked = settings.hapticsEnabled,
                                    onCheckedChange = { vm.store.setHapticsEnabled(it); if (!it) haptics.tick() },
                                )
                            },
                        )
                        SettingsDivider()
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("代码字号", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text("独立于系统字体缩放，仅影响代码与 diff", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${settings.codeFontSizeSp} sp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = settings.codeFontSizeSp.toFloat(),
                                onValueChange = { vm.store.setCodeFontSize(it.roundToInt()) },
                                valueRange = 10f..22f,
                                steps = 11,
                                onValueChangeFinished = { haptics.tick() },
                            )
                            val sampleSize = LocalCodeFontSize.current
                            Text(
                                "fun main() = println(\"Hello GiteeLite\")",
                                fontFamily = FontFamily.Monospace,
                                fontSize = sampleSize.sp,
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                            )
                        }
                        SettingsDivider()
                        Text(
                            "字体与动画：中文使用系统字体回退，应用遵循系统字体放大与“移除动画”设置。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            item { SettingsGroupTitle("通知") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("仅应用内通知列表，无系统推送", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "V1 不申请通知权限，不接入 vivo Push / 联盟统一推送，也不后台轮询未读数。未读数只在应用进入前台、发现页下拉刷新、切回发现 Tab 时刷新。通知标记已读（PATCH/PUT）只由你的操作触发。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SettingsGroupTitle("存储") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("缓存占用", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text("API 响应与图片缓存（上限约 50MB，按 LRU 清理）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(cacheSize?.let { formatBytes(it) } ?: "计算中…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            vm.store.clearCache()
                                            ImageLoader.clearMemory()
                                        }
                                        cacheTick++
                                        haptics.confirm()
                                        snackbar.showSnackbar("缓存已清除（令牌、收藏、历史保留）")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("清除缓存") }
                            OutlinedButton(
                                onClick = {
                                    vm.store.clearHistory()
                                    vm.store.clearSearchHistory()
                                    haptics.confirm()
                                    scope.launch { snackbar.showSnackbar("浏览历史与搜索历史已清除") }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("清除历史") }
                        }
                        Text(
                            "清除缓存不会删除令牌、账号摘要、本地收藏和浏览历史。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SettingsGroupTitle("账号") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("当前账号：${account?.let { "${it.displayName} (@${it.login})" } ?: "未知"}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("单令牌单账号，不做多账号切换；令牌使用 Android Keystore AES-256-GCM 加密，仅保存在本机。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (validating) return@OutlinedButton
                                    validating = true
                                    scope.launch {
                                        val err = vm.revalidateToken()
                                        validating = false
                                        if (err == null) haptics.confirm() else haptics.reject()
                                        snackbar.showSnackbar(err ?: "令牌有效，账号信息已更新")
                                    }
                                },
                                enabled = !validating,
                                modifier = Modifier.weight(1f),
                            ) { Text(if (validating) "校验中…" else "重新校验令牌") }
                            OutlinedButton(
                                onClick = { showLogout = true },
                                modifier = Modifier.weight(1f),
                            ) { Text("退出登录") }
                        }
                        Text("退出登录会清除 Tokens 与账号摘要；可选择是否同时清除缓存、浏览/搜索历史（本地收藏始终保留）。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item { SettingsGroupTitle("关于") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Gitee 轻览", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "非官方客户端，与 Gitee/开源中国无关联。数据来自 Gitee 开放 API v5，仅用于个人浏览与学习。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        SettingsDivider()
                        Text("隐私说明", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "• 不采集个人信息，不接入统计、广告或崩溃上报 SDK，不依赖 Google Play 服务。\n" +
                                "• 仅申请 INTERNET 与 ACCESS_NETWORK_STATE 权限，不申请存储、位置、通讯录、相册、通知、设备标识等权限。\n" +
                                "• 令牌只保存在本机并加密，不参与系统备份与换机迁移；日志不记录令牌或 Authorization 头。\n" +
                                "• V1 除通知标记已读外只发 GET 请求；不发送评论、私信，不修改仓库内容。\n" +
                                "• 本地收藏、浏览历史、搜索历史仅保存在本机，可在存储中清除。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SettingsDivider()
                        Text("开源许可", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Gitee 轻览以 Apache-2.0 协议开源。\n" +
                                "本应用使用 Jetpack Compose、Material 3、AndroidX Lifecycle、Kotlin Coroutines、kotlinx.serialization、OkHttp、AndroidSVG 等开源库，遵循各自许可证（Apache-2.0 / MIT / BSD 等）。\n" +
                                "应用图标为自绘，不使用 Gitee 官方 Logo 或商标。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.width(1.dp).padding(bottom = 16.dp)) }
        }
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("退出登录") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("将清除本机保存的令牌与账号摘要。")
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearCacheOnLogout = !clearCacheOnLogout }) {
                        Checkbox(checked = clearCacheOnLogout, onCheckedChange = null)
                        Text("同时清除缓存（图片与 API 缓存）")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearHistoryOnLogout = !clearHistoryOnLogout }) {
                        Checkbox(checked = clearHistoryOnLogout, onCheckedChange = null)
                        Text("同时清除浏览历史与搜索历史")
                    }
                    Text("本地收藏默认保留。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogout = false
                    haptics.confirm()
                    vm.logout(clearCacheOnLogout, clearHistoryOnLogout)
                }) { Text("退出登录") }
            },
            dismissButton = { TextButton(onClick = { showLogout = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingsGroupTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp))
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}
