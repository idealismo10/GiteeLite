package com.dsh.giteelite

import com.dsh.giteelite.core.auth.OAuthClient
import com.dsh.giteelite.core.data.Downloader
import com.dsh.giteelite.core.data.UpdateChecker
import com.dsh.giteelite.core.model.AppJson
import com.dsh.giteelite.core.model.NotificationThread
import com.dsh.giteelite.core.model.Parsers
import com.dsh.giteelite.core.model.Release
import com.dsh.giteelite.core.model.sortReleasesNewestFirst
import com.dsh.giteelite.core.model.parseTimeOrNull
import com.dsh.giteelite.core.network.GiteeApi
import com.dsh.giteelite.feature.notifications.groupNotificationsByRepo
import com.dsh.giteelite.navigation.DeepLink
import com.dsh.giteelite.navigation.DeepLinkParser
import com.dsh.giteelite.navigation.Screen
import com.dsh.giteelite.navigation.ScreenRoute
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureLogicTest {

    @Test
    fun deepLinkCustomSchemeParsesAllTargets() {
        assertEquals(DeepLink.Repo("o", "r"), DeepLinkParser.parse("giteelite://repo/o/r"))
        assertEquals(DeepLink.User("alice"), DeepLinkParser.parse("giteelite://user/alice"))
        assertEquals(DeepLink.Issue("o", "r", "I123"), DeepLinkParser.parse("giteelite://issue/o/r/I123"))
        assertEquals(DeepLink.Pull("o", "r", 42), DeepLinkParser.parse("giteelite://pull/o/r/42"))
        assertEquals(DeepLink.Commit("o", "r", "abc123"), DeepLinkParser.parse("giteelite://commit/o/r/abc123"))
        assertEquals(DeepLink.File("o", "r", "main", "src/A.kt"), DeepLinkParser.parse("giteelite://file/o/r/main/src/A.kt"))
        assertEquals(DeepLink.Notifications, DeepLinkParser.parse("giteelite://notifications"))
        assertEquals(DeepLink.Search("vue"), DeepLinkParser.parse("giteelite://search?q=vue"))
        assertEquals(DeepLink.Local("bookmarks"), DeepLinkParser.parse("giteelite://bookmarks"))
        assertEquals(DeepLink.Local("myrepos"), DeepLinkParser.parse("giteelite://myrepos"))
        assertNull(DeepLinkParser.parse("giteelite://unknown/abc"))
    }

    @Test
    fun deepLinkGiteeWebAndSharedText() {
        assertEquals(DeepLink.Repo("idealismo10", "GiteeLite"), DeepLinkParser.parse("https://gitee.com/idealismo10/GiteeLite"))
        assertEquals(DeepLink.Repo("idealismo10", "GiteeLite"), DeepLinkParser.parse("https://gitee.com/idealismo10/GiteeLite.git"))
        assertEquals(DeepLink.Issue("o", "r", "I9"), DeepLinkParser.parse("https://gitee.com/o/r/issues/I9?x=1#note"))
        assertEquals(DeepLink.Pull("o", "r", 12), DeepLinkParser.parse("https://gitee.com/o/r/pulls/12"))
        assertEquals(DeepLink.Commit("o", "r", "deadbeef"), DeepLinkParser.parse("https://gitee.com/o/r/commit/deadbeef"))
        assertEquals(DeepLink.File("o", "r", "master", "README.md"), DeepLinkParser.parse("https://gitee.com/o/r/blob/master/README.md"))
        assertEquals(DeepLink.User("alice"), DeepLinkParser.parse("https://gitee.com/alice"))
        assertEquals(DeepLink.Notifications, DeepLinkParser.parse("https://gitee.com/notifications"))
        assertNull(DeepLinkParser.parse("https://gitee.com/explore"))
        assertNull(DeepLinkParser.parse("https://example.com/o/r"))

        val shared = "看看这个仓库 https://gitee.com/o/r 很不错"
        assertEquals(DeepLink.Repo("o", "r"), DeepLinkParser.extractFromSharedText(shared))
        assertEquals(DeepLink.Repo("o", "r"), DeepLinkParser.extractFromSharedText("giteelite://repo/o/r 来自分享"))
        assertNull(DeepLinkParser.extractFromSharedText("没有链接的文本"))
    }

    @Test
    fun oauthUrlAndRedirectParsing() {
        val url = OAuthClient.buildAuthorizeUrl("cid", "state123")
        assertTrue(url.startsWith(OAuthClient.AUTHORIZE_URL))
        assertTrue(url.contains("client_id=cid"))
        assertTrue(url.contains("redirect_uri=giteelite%3A%2F%2Foauth%2Fcallback"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("state=state123"))
        val ok = OAuthClient.parseRedirect("giteelite://oauth/callback?code=abc&state=state123")
        assertNotNull(ok)
        assertEquals("abc", ok!!.code)
        assertEquals("state123", ok.state)
        val err = OAuthClient.parseRedirect("giteelite://oauth/callback?error=access_denied&error_description=denied")
        assertEquals("access_denied", err!!.error)
        assertEquals("denied", err.errorDescription)
        assertNull(OAuthClient.parseRedirect("https://gitee.com/oauth/callback?code=abc"))
    }

    @Test
    fun notificationGroupingPreservesOrderAndCountsUnread() {
        fun t(id: String, repo: String, unread: Boolean) = NotificationThread(
            id = id, repoFullName = repo, subjectTitle = id, unread = unread,
        )
        val groups = groupNotificationsByRepo(
            listOf(t("1", "o/a", true), t("2", "o/b", false), t("3", "o/a", false), t("4", "", true)),
        )
        assertEquals(listOf("o/a", "o/b", "其他"), groups.map { it.repo })
        assertEquals(listOf("1", "3"), groups[0].threads.map { it.id })
        assertEquals(1, groups[0].unreadCount)
        assertEquals(0, groups[1].unreadCount)
        assertEquals(1, groups[2].unreadCount)
    }

    @Test
    fun writeWhitelistAllowsOnlyCuratedOperations() {
        // 允许的协作写操作
        assertTrue(GiteeApi.isWriteAllowed("PUT", "/user/starred/o/r"))
        assertTrue(GiteeApi.isWriteAllowed("DELETE", "/user/starred/o/r"))
        assertTrue(GiteeApi.isWriteAllowed("PUT", "/user/subscriptions/o/r"))
        assertTrue(GiteeApi.isWriteAllowed("DELETE", "/user/following/alice"))
        assertTrue(GiteeApi.isWriteAllowed("POST", "/repos/o/r/forks"))
        assertTrue(GiteeApi.isWriteAllowed("POST", "/repos/o/issues"))
        assertTrue(GiteeApi.isWriteAllowed("PATCH", "/repos/o/issues/I1"))
        assertTrue(GiteeApi.isWriteAllowed("POST", "/repos/o/r/issues/I1/comments"))
        assertTrue(GiteeApi.isWriteAllowed("POST", "/repos/o/r/pulls"))
        assertTrue(GiteeApi.isWriteAllowed("PATCH", "/repos/o/r/pulls/1"))
        assertTrue(GiteeApi.isWriteAllowed("PUT", "/repos/o/r/pulls/1/merge"))
        assertTrue(GiteeApi.isWriteAllowed("POST", "/repos/o/r/pulls/1/review"))
        assertTrue(GiteeApi.isWriteAllowed("PUT", "/repos/o/r/issues/I1/labels"))
        assertTrue(GiteeApi.isWriteAllowed("PATCH", "/notifications/threads/99"))
        assertTrue(GiteeApi.isWriteAllowed("PUT", "/notifications/threads"))
        assertTrue(GiteeApi.isWriteAllowed("GET", "/repos/o/r"))

        // 仍禁止修改仓库内容、删除仓库、创建仓库、私信等
        assertFalse(GiteeApi.isWriteAllowed("PUT", "/repos/o/r/contents/a.txt"))
        assertFalse(GiteeApi.isWriteAllowed("DELETE", "/repos/o/r"))
        assertFalse(GiteeApi.isWriteAllowed("POST", "/user/repos"))
        assertFalse(GiteeApi.isWriteAllowed("POST", "/notifications/messages"))
        assertFalse(GiteeApi.isWriteAllowed("PATCH", "/repos/o/r"))
        assertFalse(GiteeApi.isWriteAllowed("POST", "/user/starred/o/r"))
        assertFalse(GiteeApi.isWriteAllowed("POST", "/repos/o/r/issues/I1/comments/delete"))
    }

    @Test
    fun updateVersionComparison() {
        assertEquals(0, UpdateChecker.compareVersions("0.3.0", "0.3.0"))
        assertEquals(0, UpdateChecker.compareVersions("v0.3.0", "0.3"))
        assertTrue(UpdateChecker.compareVersions("0.3.1", "0.3.0") > 0)
        assertTrue(UpdateChecker.compareVersions("1.0.0", "0.9.9") > 0)
        assertTrue(UpdateChecker.compareVersions("0.2.9", "0.3.0") < 0)
        assertEquals(0, UpdateChecker.compareVersions("0.3.0-beta", "0.3.0"))
    }

    @Test
    fun downloadFileNameSanitized() {
        assertEquals("a.txt", Downloader.sanitizeFileName("dir/a.txt"))
        assertEquals("a_b.txt", Downloader.sanitizeFileName("a:b.txt"))
        assertEquals("download.bin", Downloader.sanitizeFileName("   "))
        assertEquals("x.txt", Downloader.sanitizeFileName("x.txt."))
        assertEquals(120, Downloader.sanitizeFileName("a".repeat(300)).length)
    }

    @Test
    fun releaseAssetsUseBrowserDownloadUrl() {
        val rel = Parsers.release(AppJson.parseToJsonElement("""
            {"id": 1, "tag_name": "v1.0.0", "name": "First", "body": "notes",
             "assets": [{"name": "app.apk", "browser_download_url": "https://gitee.com/o/r/releases/download/v1.0.0/app.apk", "size": 12345}]}
        """.trimIndent()).jsonObject)
        assertEquals("v1.0.0", rel.tagName)
        assertEquals(1, rel.assets.size)
        assertEquals("https://gitee.com/o/r/releases/download/v1.0.0/app.apk", rel.assets[0].downloadUrl)
        assertEquals(12345, rel.assets[0].size)
    }

    @Test
    fun releasesSortedNewestFirst() {
        val sorted = sortReleasesNewestFirst(
            listOf(
                Release(id = 1, tagName = "v0.1.0", createdAt = "2026-12-24T00:48:43+08:00"),
                Release(id = 2, tagName = "v0.3.0", publishedAt = "2026-12-24T18:00:00+08:00", createdAt = "2026-12-24T17:00:00+08:00"),
                Release(id = 3, tagName = "v0.2.0", createdAt = "2026-12-24T12:24:44+08:00"),
            ),
        )
        assertEquals(listOf("v0.3.0", "v0.2.0", "v0.1.0"), sorted.map { it.tagName })
        assertEquals(listOf("v0.2.0", "v0.1.0"), sortReleasesNewestFirst(listOf(
            Release(id = 1, tagName = "v0.1.0", createdAt = "2026-12-24T00:48:43+08:00"),
            Release(id = 2, tagName = "v0.2.0", createdAt = "2026-12-24T12:24:44+08:00"),
        )).map { it.tagName })
    }

    @Test
    fun searchReposShapeParsed() {
        val repo = Parsers.repo(AppJson.parseToJsonElement("""
            {
              "id": 52127841, "title": "Leng/LiveBridge", "name": "LiveBridge",
              "url": "https://gitee.com/idealismo10/LiveBridge",
              "description": "实况互通", "stars": 12, "forks": 3, "license": "Apache-2.0",
              "last_push_at": "2026-12-24 06:25:21", "owner": "idealismo10", "path": "LiveBridge",
              "languages": ["Kotlin", "Python"],
              "created_at": "2026-12-13 20:19:38", "updated_at": "2026-12-24 06:25:21"
            }
        """.trimIndent()).jsonObject)
        assertEquals("idealismo10/LiveBridge", repo.fullName)
        assertEquals("idealismo10", repo.owner)
        assertEquals("LiveBridge", repo.name)
        assertEquals("https://gitee.com/idealismo10/LiveBridge", repo.htmlUrl)
        assertEquals(12, repo.stars)
        assertEquals(3, repo.forks)
        assertEquals("Kotlin", repo.language)
        val t = parseTimeOrNull(repo.pushedAt)
        assertNotNull(t)
        assertEquals(8 * 3600, t!!.offset.totalSeconds)
        assertEquals(2026, t.year)
    }

    @Test
    fun screenRouteRoundTripsAllKinds() {
        val screens = listOf(
            Screen.RepoDetail("o", "r"),
            Screen.UserProfile("alice"),
            Screen.IssueDetail("o", "r", "I1"),
            Screen.PullDetail("o", "r", 7),
            Screen.CommitDetail("o", "r", "abc"),
            Screen.FileViewer("o", "r", "a/b c.kt", "main"),
            Screen.Notifications("unread"),
            Screen.MyRepos(true),
            Screen.MySubscriptions,
            Screen.Settings,
            Screen.NotificationDetail(NotificationThread(
                id = "1", repoFullName = "o/r", subjectTitle = "t|x", subjectType = "Issue",
                unread = true, updatedAt = "2026-12-24T00:00:00+08:00",
            )),
        )
        screens.forEach { s ->
            val route = ScreenRoute.encode(s)
            assertEquals(s, ScreenRoute.decode(route))
        }
    }
}
