package com.dsh.giteelite.feature.settings

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.BuildConfig
import com.dsh.giteelite.core.data.ThemeMode
import com.dsh.giteelite.core.data.UpdateChecker
import com.dsh.giteelite.core.data.UpdateInfo
import com.dsh.giteelite.core.notify.NotificationSync
import com.dsh.giteelite.core.notify.NotificationSyncScheduler
import com.dsh.giteelite.core.ui.OneShotKit
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.ImageLoader
import com.dsh.giteelite.core.ui.LocalCodeFontSize
import com.dsh.giteelite.core.ui.formatBytes
import com.dsh.giteelite.core.ui.rememberAppHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var pendingRemoveLogin by remember { mutableStateOf<String?>(null) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.store.setSystemNotificationsEnabled(true)
            NotificationSyncScheduler.apply(context, true, vm.settings.value.notificationSyncMinutes)
            NotificationSyncScheduler.syncNow(context)
            haptics.confirm()
            scope.launch { snackbar.showSnackbar("已开启系统通知（后台周期同步）") }
        } else {
            vm.store.setSystemNotificationsEnabled(false)
            NotificationSyncScheduler.apply(context, false, vm.settings.value.notificationSyncMinutes)
            haptics.reject()
            scope.launch { snackbar.showSnackbar("未授予通知权限，系统通知保持关闭") }
        }
    }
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
                        val oneShotSupported = OneShotKit.isSupported()
                        SettingsRow(
                            title = "一镜到底（金标联盟 SharedViewKit）",
                            subtitle = if (oneShotSupported) "全应用卡片/列表项 → 独立详情页无缝转场；关闭后使用应用内导航" else "当前设备未声明支持，自动回退应用内导航",
                            onClick = if (oneShotSupported) ({
                                val next = !settings.oneShotEnabled
                                vm.store.setOneShotEnabled(next)
                                haptics.toggle(next)
                            }) else null,
                            trailing = {
                                Switch(
                                    checked = settings.oneShotEnabled && oneShotSupported,
                                    onCheckedChange = { vm.store.setOneShotEnabled(it); haptics.toggle(it) },
                                    enabled = oneShotSupported,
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
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsRow(
                            title = "系统通知（后台周期同步）",
                            subtitle = "使用 WorkManager 定期拉取未读数并通过系统通知提醒；需通知权限",
                            onClick = {
                                val next = !settings.systemNotificationsEnabled
                                if (next) {
                                    val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        vm.store.setSystemNotificationsEnabled(true)
                                        NotificationSyncScheduler.apply(context, true, settings.notificationSyncMinutes)
                                        NotificationSyncScheduler.syncNow(context)
                                        haptics.confirm()
                                    } else {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    vm.store.setSystemNotificationsEnabled(false)
                                    NotificationSyncScheduler.apply(context, false, settings.notificationSyncMinutes)
                                    vm.store.setLastNotifiedUnread(-1)
                                    NotificationSync.cancel(context)
                                    haptics.tick()
                                }
                            },
                            trailing = {
                                Switch(
                                    checked = settings.systemNotificationsEnabled,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                                            if (hasPerm) {
                                                vm.store.setSystemNotificationsEnabled(true)
                                                NotificationSyncScheduler.apply(context, true, settings.notificationSyncMinutes)
                                                NotificationSyncScheduler.syncNow(context)
                                                haptics.confirm()
                                            } else {
                                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        } else {
                                            vm.store.setSystemNotificationsEnabled(false)
                                            NotificationSyncScheduler.apply(context, false, settings.notificationSyncMinutes)
                                            vm.store.setLastNotifiedUnread(-1)
                                            NotificationSync.cancel(context)
                                            haptics.tick()
                                        }
                                    },
                                )
                            },
                        )
                        if (settings.systemNotificationsEnabled) {
                            Text("同步间隔", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(15 to "15 分钟", 30 to "30 分钟", 60 to "1 小时", 120 to "2 小时").forEach { (m, label) ->
                                    FilterChip(
                                        selected = settings.notificationSyncMinutes == m,
                                        onClick = {
                                            haptics.tick()
                                            vm.store.setNotificationSyncMinutes(m)
                                            NotificationSyncScheduler.apply(context, true, m)
                                        },
                                        label = { Text(label, maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                        }
                        Text(
                            "说明：Gitee 没有公开的移动端推送接口，本应用也未接入 vivo Push / 金标联盟统一推送（需要厂商凭证）。当前使用 WorkManager 本地周期同步作为兜底；系统省电策略可能延迟提醒。仅在你主动开启后申请 POST_NOTIFICATIONS 权限。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SettingsGroupTitle("安全与隐私") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        val deviceSecure = km?.isDeviceSecure == true
                        SettingsRow(
                            title = "应用锁（生物识别 / 锁屏密码）",
                            subtitle = if (deviceSecure) "启动或超时返回时验证身份；开启后一镜到底自动回退应用内导航" else "请先在系统设置中设置锁屏密码或生物识别",
                            onClick = {
                                val next = !settings.biometricLockEnabled
                                if (next && !deviceSecure) {
                                    haptics.reject()
                                    scope.launch { snackbar.showSnackbar("请先在系统设置中设置锁屏密码或生物识别") }
                                } else {
                                    vm.store.setBiometricLockEnabled(next)
                                    haptics.toggle(next)
                                }
                            },
                            trailing = {
                                Switch(
                                    checked = settings.biometricLockEnabled,
                                    onCheckedChange = { checked ->
                                        if (checked && !deviceSecure) {
                                            haptics.reject()
                                            scope.launch { snackbar.showSnackbar("请先在系统设置中设置锁屏密码或生物识别") }
                                        } else {
                                            vm.store.setBiometricLockEnabled(checked)
                                            haptics.toggle(checked)
                                        }
                                    },
                                    enabled = deviceSecure || settings.biometricLockEnabled,
                                )
                            },
                        )
                        if (settings.biometricLockEnabled) {
                            Text("锁定时机", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(-1 to "仅冷启动", 0 to "立即", 60 to "1 分钟", 300 to "5 分钟").forEach { (sec, label) ->
                                    FilterChip(
                                        selected = settings.lockTimeoutSec == sec,
                                        onClick = { haptics.tick(); vm.store.setLockTimeoutSec(sec) },
                                        label = { Text(label, maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                            OutlinedButton(onClick = { haptics.tick(); vm.lockNow() }) { Text("立即锁定") }
                        }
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
                        accounts.forEach { u ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Avatar(u.avatarUrl.ifBlank { null }, u.login, 32.dp)
                                Column(Modifier.weight(1f)) {
                                    Text("${u.displayName} (@${u.login})", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    if (u.login.equals(account?.login, true)) {
                                        Text("当前账号", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                if (!u.login.equals(account?.login, true)) {
                                    TextButton(onClick = {
                                        val err = vm.switchAccount(u.login)
                                        if (err != null) {
                                            haptics.reject()
                                            scope.launch { snackbar.showSnackbar(err) }
                                        } else {
                                            haptics.confirm()
                                        }
                                    }) { Text("切换") }
                                }
                                TextButton(onClick = { pendingRemoveLogin = u.login }) { Text("移除") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { haptics.tick(); vm.startAddAccount() }, modifier = Modifier.weight(1f)) { Text("添加账号") }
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
                        }
                        OutlinedButton(onClick = { showLogout = true }, modifier = Modifier.fillMaxWidth()) { Text("退出当前账号") }
                        Text("支持多账号：每个账号的令牌分别用 Android Keystore AES-256-GCM 加密保存在本机；退出当前账号会清除该账号令牌并自动切换到下一个已保存账号。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item { SettingsGroupTitle("关于") }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Gitee 轻览", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = {
                                if (checkingUpdate) return@OutlinedButton
                                checkingUpdate = true
                                scope.launch {
                                    try {
                                        updateInfo = UpdateChecker.check(BuildConfig.VERSION_NAME)
                                        showUpdateDialog = true
                                    } catch (e: Exception) {
                                        snackbar.showSnackbar("检查更新失败：${e.message ?: "请检查网络"}")
                                    } finally {
                                        checkingUpdate = false
                                    }
                                }
                            },
                            enabled = !checkingUpdate,
                        ) { Text(if (checkingUpdate) "检查中…" else "检查更新") }
                        Text(
                            "非官方客户端，与 Gitee/开源中国无关联。数据来自 Gitee 开放 API v5，仅用于个人浏览与学习。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        SettingsDivider()
                        Text("隐私说明", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "• 不采集个人信息，不接入统计、广告或崩溃上报 SDK，不依赖 Google Play 服务。\n" +
                                "• 本应用声明 INTERNET、ACCESS_NETWORK_STATE；POST_NOTIFICATIONS 与 USE_BIOMETRIC 仅在你主动开启系统通知/应用锁时使用。WorkManager 合并清单会附带 WAKE_LOCK、RECEIVE_BOOT_COMPLETED、FOREGROUND_SERVICE（用于可选的后台通知同步）；不申请存储、位置、通讯录、相册、设备标识等权限。\n" +
                                "• 令牌只保存在本机并加密，不参与系统备份与换机迁移；日志不记录令牌或 Authorization 头。\n" +
                                "• 写操作由你主动触发：Star/Watch/Fork/Follow、Issue/PR 评论与状态、创建 Issue/PR、审查/测试/合并、通知标已读；不修改仓库代码内容、不删除仓库、不发送私信。\n" +
                                "• 本地收藏、浏览历史、搜索历史仅保存在本机，可在存储中清除。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SettingsDivider()
                        Text("开源许可", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Gitee 轻览以 Apache-2.0 协议开源。\n" +
                                "本应用使用 Jetpack Compose、Material 3、AndroidX Lifecycle、WorkManager、Kotlin Coroutines、kotlinx.serialization、OkHttp、AndroidSVG 等开源库，遵循各自许可证（Apache-2.0 / MIT / BSD 等）。\n" +
                                "一镜到底转场使用金标联盟（ITGSA）SharedViewKit（gsai.sdk:sharedview-kit 1.0.0.5，闭源 SDK，授权与使用以 SDK 发布说明为准）；设备不支持时自动回退应用内导航。\n" +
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
            title = { Text("退出当前账号") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("将清除当前账号保存在本机的令牌与账号摘要；如还有其他已保存账号会自动切换。")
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
                }) { Text("退出当前账号") }
            },
            dismissButton = { TextButton(onClick = { showLogout = false }) { Text("取消") } },
        )
    }

    val removeLogin = pendingRemoveLogin
    if (removeLogin != null) {
        AlertDialog(
            onDismissRequest = { pendingRemoveLogin = null },
            title = { Text("移除账号？") },
            text = { Text("将删除本机保存的 @$removeLogin 令牌与账号摘要，不影响 Gitee 上的账号数据。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRemoveLogin = null
                    vm.removeAccount(removeLogin)
                    haptics.confirm()
                    scope.launch { snackbar.showSnackbar("已移除账号 @$removeLogin") }
                }) { Text("移除") }
            },
            dismissButton = { TextButton(onClick = { pendingRemoveLogin = null }) { Text("取消") } },
        )
    }

    if (showUpdateDialog && updateInfo != null) {
        val info = updateInfo!!
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text(if (info.hasUpdate) "发现新版本 ${info.latestVersion}" else "已是最新版本") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("当前版本：${info.currentVersion} · 最新版本：${info.latestVersion}", style = MaterialTheme.typography.bodySmall)
                    if (info.notes.isNotBlank()) {
                        Text(info.notes.take(600), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                if (info.htmlUrl.isNotBlank()) {
                    TextButton(onClick = {
                        showUpdateDialog = false
                        context.openInBrowser(info.htmlUrl)
                    }) { Text("打开发布页") }
                }
            },
            dismissButton = { TextButton(onClick = { showUpdateDialog = false }) { Text("关闭") } },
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
