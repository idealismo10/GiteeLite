package com.dsh.giteelite

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.GiteeLiteTheme
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.feature.auth.LoginScreen
import com.dsh.giteelite.feature.home.HomeRoot
import com.dsh.giteelite.feature.me.BookmarksScreen
import com.dsh.giteelite.feature.me.HistoryScreen
import com.dsh.giteelite.feature.me.MeRoot
import com.dsh.giteelite.feature.me.MyIssuesScreen
import com.dsh.giteelite.feature.me.MyPullsScreen
import com.dsh.giteelite.feature.me.MyReposScreen
import com.dsh.giteelite.feature.me.MySubscriptionsScreen
import com.dsh.giteelite.feature.notifications.NotificationDetailScreen
import com.dsh.giteelite.feature.notifications.NotificationsScreen
import com.dsh.giteelite.feature.repo.CommitDetailScreen
import com.dsh.giteelite.feature.repo.CommitsScreen
import com.dsh.giteelite.feature.repo.ContributorsScreen
import com.dsh.giteelite.feature.repo.FileViewerScreen
import com.dsh.giteelite.feature.repo.IssueDetailScreen
import com.dsh.giteelite.feature.repo.PullDetailScreen
import com.dsh.giteelite.feature.repo.ReleasesScreen
import com.dsh.giteelite.feature.repo.RepoDetailScreen
import com.dsh.giteelite.feature.search.SearchRoot
import com.dsh.giteelite.feature.settings.SettingsScreen
import com.dsh.giteelite.feature.user.UserProfileScreen
import com.dsh.giteelite.navigation.AppTab
import com.dsh.giteelite.navigation.Screen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val session by vm.session.collectAsStateWithLifecycle()
            LaunchedEffect(session) {
                if (session is SessionState.NeedLogin) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            GiteeLiteTheme(settings) {
                when (val s = session) {
                    SessionState.Checking -> StartupScreen()
                    is SessionState.NeedLogin -> LoginScreen(vm, s.message)
                    is SessionState.Ready -> AppRoot(vm)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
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
                when (tab) {
                    AppTab.HOME -> HomeRoot(vm)
                    AppTab.SEARCH -> SearchRoot(vm)
                    AppTab.ME -> MeRoot(vm)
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

@Composable
private fun ScreenHost(screen: Screen, vm: AppViewModel) {
    when (screen) {
        is Screen.RepoDetail -> RepoDetailScreen(vm, screen.owner, screen.repo)
        is Screen.UserProfile -> UserProfileScreen(vm, screen.login)
        is Screen.Commits -> CommitsScreen(vm, screen.owner, screen.repo, screen.ref, screen.path)
        is Screen.CommitDetail -> CommitDetailScreen(vm, screen.owner, screen.repo, screen.sha)
        is Screen.IssueDetail -> IssueDetailScreen(vm, screen.owner, screen.repo, screen.number)
        is Screen.PullDetail -> PullDetailScreen(vm, screen.owner, screen.repo, screen.number)
        is Screen.FileViewer -> FileViewerScreen(vm, screen.owner, screen.repo, screen.path, screen.ref)
        is Screen.Notifications -> NotificationsScreen(vm, screen.initialFilter)
        is Screen.NotificationDetail -> NotificationDetailScreen(vm, screen.thread)
        is Screen.Releases -> ReleasesScreen(vm, screen.owner, screen.repo)
        is Screen.Contributors -> ContributorsScreen(vm, screen.owner, screen.repo)
        is Screen.MyIssues -> MyIssuesScreen(vm, screen.state)
        is Screen.MyPulls -> MyPullsScreen(vm, screen.state)
        is Screen.MyRepos -> MyReposScreen(vm, screen.privateOnly)
        Screen.MySubscriptions -> MySubscriptionsScreen(vm)
        Screen.Bookmarks -> BookmarksScreen(vm)
        Screen.History -> HistoryScreen(vm)
        Screen.Settings -> SettingsScreen(vm)
    }
}
