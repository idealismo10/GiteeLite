package com.dsh.giteelite.navigation

import androidx.compose.runtime.Composable
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.feature.me.BookmarksScreen
import com.dsh.giteelite.feature.me.HistoryScreen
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
import com.dsh.giteelite.feature.repo.NewIssueScreen
import com.dsh.giteelite.feature.repo.NewPullScreen
import com.dsh.giteelite.feature.repo.PullDetailScreen
import com.dsh.giteelite.feature.repo.ReleasesScreen
import com.dsh.giteelite.feature.repo.RepoDetailScreen
import com.dsh.giteelite.feature.search.SearchRoot
import com.dsh.giteelite.feature.settings.SettingsScreen
import com.dsh.giteelite.feature.user.UserProfileScreen

@Composable
fun RootContent(tab: AppTab, vm: AppViewModel) {
    when (tab) {
        AppTab.HOME -> com.dsh.giteelite.feature.home.HomeRoot(vm)
        AppTab.SEARCH -> SearchRoot(vm)
        AppTab.ME -> com.dsh.giteelite.feature.me.MeRoot(vm)
    }
}

@Composable
fun ScreenHost(screen: Screen, vm: AppViewModel) {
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
        is Screen.NewIssue -> NewIssueScreen(vm, screen.owner, screen.repo)
        is Screen.NewPull -> NewPullScreen(vm, screen.owner, screen.repo)
    }
}
