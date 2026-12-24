package com.dsh.giteelite

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dsh.giteelite.core.notify.NotificationSync
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.GiteeLiteTheme
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.feature.auth.LoginScreen
import com.dsh.giteelite.navigation.AppTab
import com.dsh.giteelite.navigation.RootContent
import com.dsh.giteelite.navigation.ScreenHost
import com.dsh.giteelite.navigation.Screen
import com.dsh.giteelite.widget.GiteeWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var unlockPromptPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) dispatchIntent(intent)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val session by vm.session.collectAsStateWithLifecycle()
            val locked = vm.locked
            LaunchedEffect(session) {
                if (session is SessionState.NeedLogin) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            LaunchedEffect(locked) {
                if (locked) requestUnlock()
            }
            GiteeLiteTheme(settings) {
                when (val s = session) {
                    SessionState.Checking -> StartupScreen()
                    is SessionState.NeedLogin -> LoginScreen(vm, s.message)
                    is SessionState.Ready -> {
                        if (locked) {
                            LockScreen(onUnlock = { requestUnlock() })
                        } else {
                            AppRoot(vm)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
    }

    override fun onStop() {
        super.onStop()
        vm.onBackground()
    }

    private fun dispatchIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.dataString
                if (!data.isNullOrBlank()) {
                    if (data.startsWith("giteelite://oauth", ignoreCase = true)) {
                        lifecycleScope.launch {
                            val err = vm.handleOAuthRedirect(data)
                            if (err != null) Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
                        }
                    } else {
                        vm.handleDeepLinkUri(data)
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                if (text.isNotBlank() && !vm.handleSharedText(text)) {
                    vm.openSearch(text.trim().take(60))
                }
            }
        }
        if (intent.getBooleanExtra(NotificationSync.EXTRA_OPEN_NOTIFICATIONS, false)) {
            intent.removeExtra(NotificationSync.EXTRA_OPEN_NOTIFICATIONS)
            vm.openNotifications()
        }
        intent.getStringExtra(GiteeWidgetProvider.EXTRA_WIDGET_ACTION)?.let {
            intent.removeExtra(GiteeWidgetProvider.EXTRA_WIDGET_ACTION)
            vm.openFromWidget(it)
        }
        // 从桌面快捷方式启动时，SCHORTCUT 的 data 走 ACTION_VIEW 已在上方处理
    }

    private fun requestUnlock() {
        if (!vm.locked || unlockPromptPending) return
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isDeviceSecure) {
            // 设备未设置锁屏，避免把用户锁在门外
            vm.unlock()
            return
        }
        unlockPromptPending = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val executor = ContextCompat.getMainExecutor(this)
            val prompt = BiometricPrompt.Builder(this)
                .setTitle("解锁 Gitee 轻览")
                .setSubtitle("验证身份后继续浏览")
                .setNegativeButton("取消", executor) { _, _ -> unlockPromptPending = false }
                .build()
            prompt.authenticate(
                CancellationSignal(),
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        unlockPromptPending = false
                        vm.unlock()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        unlockPromptPending = false
                        // 1=硬件不可用，11=未录入生物识别，12=无可用生物识别：回退到锁屏密码
                        if (errorCode == 1 || errorCode == 11 || errorCode == 12) {
                            confirmDeviceCredential(km)
                        }
                    }
                },
            )
        } else {
            unlockPromptPending = false
            confirmDeviceCredential(km)
        }
    }

    private fun confirmDeviceCredential(km: KeyguardManager) {
        val intent = km.createConfirmDeviceCredentialIntent("解锁 Gitee 轻览", "验证身份后继续浏览")
        if (intent != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_UNLOCK)
        } else {
            vm.unlock()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_UNLOCK) {
            unlockPromptPending = false
            if (resultCode == Activity.RESULT_OK) vm.unlock()
        }
    }

    private companion object {
        const val REQ_UNLOCK = 301
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Box(
                Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(34.dp))
            }
            Text("Gitee 轻览已锁定", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "已启用生物识别应用锁，验证身份后继续浏览。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onUnlock) { Text("解锁") }
        }
    }
}

@Composable
private fun StartupScreen() {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.size(64.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Code, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(34.dp))
            }
            Text("Gitee 轻览", style = MaterialTheme.typography.titleLarge)
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    val stateHolder = rememberSaveableStateHolder()
    val tab = vm.selectedTab
    val stack = vm.stacks[tab]
    val current = stack?.lastOrNull()
    val unread by vm.unread.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()

    BackHandler(enabled = current != null) { vm.back() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (current == null) {
            NavigationSuiteScaffold(
                navigationSuiteItems = {
                    item(
                        selected = tab == AppTab.HOME,
                        onClick = { haptics.tick(); vm.selectTab(AppTab.HOME) },
                        icon = {
                            BadgedBox(badge = {
                                val u = unread ?: 0
                                if (u > 0) Badge { Text(if (u > 99) "99+" else u.toString()) }
                            }) {
                                Icon(Icons.Default.Home, contentDescription = "发现")
                            }
                        },
                        label = { Text(AppTab.HOME.label) },
                    )
                    item(
                        selected = tab == AppTab.SEARCH,
                        onClick = { haptics.tick(); vm.selectTab(AppTab.SEARCH) },
                        icon = { Icon(Icons.Default.Search, contentDescription = "搜索") },
                        label = { Text(AppTab.SEARCH.label) },
                    )
                    item(
                        selected = tab == AppTab.ME,
                        onClick = { haptics.tick(); vm.selectTab(AppTab.ME) },
                        icon = {
                            BadgedBox(badge = {
                                val u = unread ?: 0
                                if (u > 0) Badge { Text(if (u > 99) "99+" else u.toString()) }
                            }) {
                                Icon(Icons.Default.Person, contentDescription = "我的")
                            }
                        },
                        label = { Text(AppTab.ME.label) },
                    )
                },
            ) {
                stateHolder.SaveableStateProvider("root_${tab.name}") {
                    RootContent(tab, vm)
                }
            }
        } else if (wide) {
            // 平板/折叠屏双栏：左栏保留上一级（或根页面），右栏显示当前详情
            val left = if (stack.size >= 2) stack[stack.size - 2] else null
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.42f).fillMaxHeight()) {
                    if (left != null) {
                        stateHolder.SaveableStateProvider("pane_left_${tab.name}_$left") {
                            ScreenHost(left, vm)
                        }
                    } else {
                        stateHolder.SaveableStateProvider("root_${tab.name}") {
                            RootContent(tab, vm)
                        }
                    }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Box(Modifier.weight(0.58f).fillMaxHeight()) {
                    stateHolder.SaveableStateProvider("pane_right_${tab.name}_$current") {
                        ScreenHost(current, vm)
                    }
                }
            }
        } else {
            val key = "${tab.name}_${current}"
            stateHolder.SaveableStateProvider(key) {
                ScreenHost(current, vm)
            }
        }
    }
}
