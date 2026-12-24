package com.dsh.giteelite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.core.ui.GiteeLiteTheme
import com.dsh.giteelite.core.ui.OneShotKit
import com.dsh.giteelite.feature.auth.LoginScreen
import com.dsh.giteelite.navigation.AppTab
import com.dsh.giteelite.navigation.Screen
import com.dsh.giteelite.navigation.ScreenHost
import com.dsh.giteelite.navigation.ScreenRoute

/**
 * 一镜到底独立详情 Activity（历史类名保留）：接收通用 Screen 路由与源卡片 Bitmap/坐标，
 * 展示任意目标页面及其内部导航栈。返回时通过 SharedViewKit 刷新落点；
 * 设备不支持或未传参时由调用方回退到主 Activity 单栈导航。
 */
class RepoDetailActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var closeApplied = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val route = intent.getStringExtra(OneShotKit.EXTRA_ROUTE)
        val screen = ScreenRoute.decode(route) ?: run {
            val owner = intent.getStringExtra(OneShotKit.EXTRA_OWNER)
            val repo = intent.getStringExtra(OneShotKit.EXTRA_REPO)
            if (!owner.isNullOrBlank() && !repo.isNullOrBlank()) Screen.RepoDetail(owner, repo) else null
        }
        if (screen == null) {
            finish()
            return
        }
        vm.openScreenAsRoot(screen)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val session by vm.session.collectAsStateWithLifecycle()
            GiteeLiteTheme(settings) {
                when (session) {
                    SessionState.Checking -> Box(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }

                    is SessionState.NeedLogin -> {
                        if (vm.addAccountMode) {
                            LoginScreen(vm, (session as? SessionState.NeedLogin)?.message)
                        } else {
                            LaunchedEffect(Unit) { finish() }
                        }
                    }

                    is SessionState.Ready -> {
                        val stack = vm.stacks[AppTab.HOME]
                        val current = stack?.lastOrNull()
                        if (current == null) {
                            LaunchedEffect(Unit) { finish() }
                        } else {
                            BackHandler {
                                if ((stack?.size ?: 0) > 1) vm.back() else finish()
                            }
                            ScreenHost(current, vm)
                        }
                    }
                }
            }
        }
    }

    override fun finish() {
        if (!closeApplied) {
            closeApplied = true
            runCatching { OneShotKit.overrideOnReturn(this, intent) }
        }
        super.finish()
    }
}
