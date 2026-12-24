package com.dsh.giteelite.navigation

import com.dsh.giteelite.core.model.NotificationThread

enum class AppTab(val label: String) {
    HOME("发现"), SEARCH("搜索"), ME("我的")
}

sealed interface Screen {
    data class RepoDetail(val owner: String, val repo: String) : Screen
    data class UserProfile(val login: String) : Screen
    data class Commits(val owner: String, val repo: String, val ref: String, val path: String? = null) : Screen
    data class CommitDetail(val owner: String, val repo: String, val sha: String) : Screen
    data class IssueDetail(val owner: String, val repo: String, val number: String) : Screen
    data class PullDetail(val owner: String, val repo: String, val number: Int) : Screen
    data class FileViewer(val owner: String, val repo: String, val path: String, val ref: String) : Screen
    data class Notifications(val initialFilter: String = "all") : Screen
    data class NotificationDetail(val thread: NotificationThread) : Screen
    data class Releases(val owner: String, val repo: String) : Screen
    data class Contributors(val owner: String, val repo: String) : Screen
    data class MyIssues(val state: String = "all") : Screen
    data class MyPulls(val state: String = "all") : Screen
    data class MyRepos(val privateOnly: Boolean = false) : Screen
    data object MySubscriptions : Screen
    data object Bookmarks : Screen
    data object History : Screen
    data object Settings : Screen
    data class NewIssue(val owner: String, val repo: String) : Screen
    data class NewPull(val owner: String, val repo: String) : Screen
}

data class NotificationTarget(
    val owner: String,
    val repo: String,
    val kind: TargetKind,
    val number: String? = null,
    val sha: String? = null,
)

enum class TargetKind { ISSUE, PULL, COMMIT, REPO }

/** 从通知的 subject.url / html_url / subject.type 推断应用内跳转目标。 */
fun parseNotificationTarget(thread: NotificationThread): NotificationTarget? {
    val candidates = listOf(thread.subjectUrl, thread.htmlUrl).filter { it.isNotBlank() }
    val repo = thread.repoFullName.takeIf { it.contains('/') }
    for (url in candidates) {
        val clean = url.substringBefore('?').substringBefore('#')
        val repoMatch = Regex("/(?:api/v5/repos/)?([^/]+)/([^/]+)/(issues|pulls|pull|commit|commits|commits?)/([^/]+)").find(clean)
        if (repoMatch != null) {
            val owner = repoMatch.groupValues[1]
            val name = repoMatch.groupValues[2].removeSuffix(".git")
            val kindRaw = repoMatch.groupValues[3]
            val tail = repoMatch.groupValues[4]
            val kind = when {
                kindRaw == "issues" -> TargetKind.ISSUE
                kindRaw == "pulls" || kindRaw == "pull" -> TargetKind.PULL
                else -> TargetKind.COMMIT
            }
            return when (kind) {
                TargetKind.COMMIT -> NotificationTarget(owner, name, kind, sha = tail)
                else -> NotificationTarget(owner, name, kind, number = tail)
            }
        }
    }
    if (repo != null) {
        val (o, r) = repo.split('/', limit = 2)
        return when (thread.subjectType.lowercase()) {
            "issue" -> NotificationTarget(o, r, TargetKind.ISSUE, number = extractNumber(thread))
            "pullrequest", "pull_request", "pull" -> NotificationTarget(o, r, TargetKind.PULL, number = extractNumber(thread))
            else -> NotificationTarget(o, r, TargetKind.REPO)
        }
    }
    return null
}

private fun extractNumber(t: NotificationThread): String? {
    return Regex("[#!]?(\\d+)\\s*$").find(t.subjectTitle.trim())?.groupValues?.get(1)
}
