package com.dsh.giteelite.navigation

import com.dsh.giteelite.core.model.NotificationThread
import java.net.URLDecoder
import java.net.URLEncoder

/** Screen ↔ 字符串路由：供一镜到底独立详情 Activity 通过 Intent 携带任意目标页面。 */
object ScreenRoute {
    private const val SEP = "|"

    private fun enc(s: String?): String = URLEncoder.encode(s.orEmpty(), "UTF-8")
    private fun dec(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Exception) {
        s
    }
    private fun bool(b: Boolean): String = if (b) "1" else "0"
    private fun nullable(s: String): String? = s.takeIf { it.isNotBlank() }

    fun encode(screen: Screen): String = when (screen) {
        is Screen.RepoDetail -> listOf("repo", enc(screen.owner), enc(screen.repo))
        is Screen.UserProfile -> listOf("user", enc(screen.login))
        is Screen.Commits -> listOf("commits", enc(screen.owner), enc(screen.repo), enc(screen.ref), enc(screen.path))
        is Screen.CommitDetail -> listOf("commit", enc(screen.owner), enc(screen.repo), enc(screen.sha))
        is Screen.IssueDetail -> listOf("issue", enc(screen.owner), enc(screen.repo), enc(screen.number))
        is Screen.PullDetail -> listOf("pull", enc(screen.owner), enc(screen.repo), screen.number.toString())
        is Screen.FileViewer -> listOf("file", enc(screen.owner), enc(screen.repo), enc(screen.path), enc(screen.ref))
        is Screen.Notifications -> listOf("notifications", enc(screen.initialFilter))
        is Screen.NotificationDetail -> {
            val t = screen.thread
            listOf(
                "notification", enc(t.id), enc(t.repoFullName), enc(t.repoHtmlUrl), enc(t.subjectTitle),
                enc(t.subjectType), enc(t.subjectUrl), enc(t.htmlUrl), enc(t.reason), enc(t.updatedAt),
                enc(t.createdAt), enc(t.lastReadAt), bool(t.unread), enc(t.actorLogin), enc(t.actorAvatar),
            )
        }
        is Screen.Releases -> listOf("releases", enc(screen.owner), enc(screen.repo))
        is Screen.Contributors -> listOf("contributors", enc(screen.owner), enc(screen.repo))
        is Screen.MyIssues -> listOf("my_issues", enc(screen.state))
        is Screen.MyPulls -> listOf("my_pulls", enc(screen.state))
        is Screen.MyRepos -> listOf("my_repos", bool(screen.privateOnly))
        Screen.MySubscriptions -> listOf("subscriptions")
        Screen.Bookmarks -> listOf("bookmarks")
        Screen.History -> listOf("history")
        Screen.Settings -> listOf("settings")
        is Screen.NewIssue -> listOf("new_issue", enc(screen.owner), enc(screen.repo))
        is Screen.NewPull -> listOf("new_pull", enc(screen.owner), enc(screen.repo))
    }.joinToString(SEP)

    fun decode(route: String?): Screen? {
        if (route.isNullOrBlank()) return null
        val p = route.split(SEP).map { dec(it) }
        fun arg(i: Int): String = p.getOrElse(i) { "" }
        return when (p.firstOrNull()) {
            "repo" -> if (p.size >= 3) Screen.RepoDetail(arg(1), arg(2)) else null
            "user" -> if (p.size >= 2) Screen.UserProfile(arg(1)) else null
            "commits" -> if (p.size >= 4) Screen.Commits(arg(1), arg(2), arg(3), nullable(arg(4))) else null
            "commit" -> if (p.size >= 4) Screen.CommitDetail(arg(1), arg(2), arg(3)) else null
            "issue" -> if (p.size >= 4) Screen.IssueDetail(arg(1), arg(2), arg(3)) else null
            "pull" -> if (p.size >= 4) arg(3).toIntOrNull()?.let { Screen.PullDetail(arg(1), arg(2), it) } else null
            "file" -> if (p.size >= 5) Screen.FileViewer(arg(1), arg(2), arg(3), arg(4)) else null
            "notifications" -> Screen.Notifications(arg(1).ifBlank { "all" })
            "notification" -> if (p.size >= 15) {
                Screen.NotificationDetail(
                    NotificationThread(
                        id = arg(1),
                        repoFullName = arg(2),
                        repoHtmlUrl = arg(3),
                        subjectTitle = arg(4),
                        subjectType = arg(5),
                        subjectUrl = arg(6),
                        htmlUrl = arg(7),
                        reason = arg(8),
                        updatedAt = nullable(arg(9)),
                        createdAt = nullable(arg(10)),
                        lastReadAt = nullable(arg(11)),
                        unread = arg(12) == "1" || arg(12).equals("true", true),
                        actorLogin = arg(13),
                        actorAvatar = arg(14),
                    ),
                )
            } else null
            "releases" -> if (p.size >= 3) Screen.Releases(arg(1), arg(2)) else null
            "contributors" -> if (p.size >= 3) Screen.Contributors(arg(1), arg(2)) else null
            "my_issues" -> Screen.MyIssues(arg(1).ifBlank { "all" })
            "my_pulls" -> Screen.MyPulls(arg(1).ifBlank { "all" })
            "my_repos" -> Screen.MyRepos(arg(1) == "1" || arg(1).equals("true", true))
            "subscriptions" -> Screen.MySubscriptions
            "bookmarks" -> Screen.Bookmarks
            "history" -> Screen.History
            "settings" -> Screen.Settings
            "new_issue" -> if (p.size >= 3) Screen.NewIssue(arg(1), arg(2)) else null
            "new_pull" -> if (p.size >= 3) Screen.NewPull(arg(1), arg(2)) else null
            else -> null
        }
    }
}
