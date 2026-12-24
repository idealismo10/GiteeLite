package com.dsh.giteelite

import com.dsh.giteelite.core.model.AppJson
import com.dsh.giteelite.core.model.Parsers
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.parseTimeOrNull
import com.dsh.giteelite.core.ui.MarkdownParser
import com.dsh.giteelite.core.ui.MdBlock
import com.dsh.giteelite.core.ui.SvgSniffer
import com.dsh.giteelite.feature.repo.normalizeRelativePath
import com.dsh.giteelite.feature.repo.resolveRepoImage
import com.dsh.giteelite.feature.repo.resolveRepoLink
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    private fun obj(s: String): JsonObject = AppJson.parseToJsonElement(s).jsonObject

    @Test
    fun parseRepoHandlesGiteeShape() {
        val r = Parsers.repo(obj("""
            {
              "id": 10919030,
              "full_name": "openharmony/docs",
              "path": "docs", "name": "docs",
              "description": "docs desc",
              "html_url": "https://gitee.com/openharmony/docs.git",
              "default_branch": "master",
              "private": false, "fork": false,
              "stargazers_count": 7602, "forks_count": 8088, "watchers_count": 1417, "open_issues_count": 1368,
              "language": "其他",
              "license": "CC-BY-4.0",
              "pushed_at": "2026-04-27T16:15:08+08:00",
              "namespace": {"path": "openharmony", "name": "OpenHarmony"},
              "owner": {"login": "openharmony_admin", "name": "openharmony", "avatar_url": "https://example/a.png"},
              "ssh_url": "git@gitee.com:openharmony/docs.git"
            }
        """.trimIndent()))
        assertEquals("openharmony/docs", r.fullName)
        assertEquals("openharmony", r.owner)
        assertEquals("docs", r.name)
        assertEquals("https://gitee.com/openharmony/docs", r.htmlUrl)
        assertEquals("CC-BY-4.0", r.license)
        assertEquals(7602, r.stars)
        assertEquals("https://gitee.com/openharmony/docs.git", r.cloneUrl)
        assertNotNull(parseTimeOrNull(r.pushedAt))
        assertEquals(8, parseTimeOrNull(r.pushedAt)!!.offset.totalSeconds / 3600)
    }

    @Test
    fun repoOwnerPrefersFullNamePrefixOverLegacyNamespace() {
        val r = Parsers.repo(obj("""
            {
              "full_name": "dromara/hutool",
              "name": "hutool", "path": "hutool",
              "html_url": "https://gitee.com/dromara/hutool",
              "namespace": {"path": "chinabugotech", "name": "dromara"},
              "owner": {"login": "chinabugotech", "name": "dromara", "avatar_url": "https://a"},
              "default_branch": "v5-master"
            }
        """.trimIndent()))
        assertEquals("dromara", r.owner)
        assertEquals("dromara/hutool", r.fullName)
        assertEquals("dromara", r.shortOwnerName)
        assertEquals("https://gitee.com/dromara/hutool", r.webUrl)
    }

    @Test
    fun parseIssueWithStringNumberAndRepoContext() {
        val i = Parsers.issue(obj("""
            {
              "id": 1, "number": "ICK4D6", "state": "closed", "title": "bug",
              "body": "body", "comments": 3,
              "user": {"login": "alice", "avatar_url": "https://a"},
              "labels": [{"name": "bug", "color": "DB2828"}],
              "created_at": "2025-07-04T20:05:07+08:00",
              "html_url": "https://gitee.com/openharmony/docs/issues/ICK4D6"
            }
        """.trimIndent()))
        assertEquals("ICK4D6", i.number)
        assertFalse(i.isOpen)
        assertEquals(3, i.comments)
        assertEquals("openharmony/docs", i.repoFullName)
        assertEquals("bug", i.labels.first().name)
    }

    @Test
    fun parsePullMergedStateAndRepos() {
        val p = Parsers.pull(obj("""
            {
              "number": 95569, "state": "open", "title": "PR", "merged_at": "2026-01-01T00:00:00+08:00",
              "head": {"ref": "feature", "sha": "abc", "repo": {"full_name": "bob/docs"}},
              "base": {"ref": "master", "sha": "def", "repo": {"full_name": "openharmony/docs"}},
              "html_url": "https://gitee.com/openharmony/docs/pulls/95569"
            }
        """.trimIndent()))
        assertTrue(p.isMerged)
        assertEquals("merged", p.statusKey)
        assertEquals("feature", p.headRef)
        assertEquals("master", p.baseRef)
        assertEquals("openharmony/docs", p.repoFullName)
    }

    @Test
    fun parseLanguagesBothShapes() {
        val a = Parsers.languages(JsonArray(listOf(obj("""{"language":"Java","color":"#b07219","percent":75.0,"bytes":750}"""), obj("""{"language":"Kotlin","color":"#A97BFF","percent":25.0,"bytes":250}"""))))
        assertEquals(2, a.size)
        assertEquals("Java", a[0].language)
        val b = Parsers.languages(obj("""{"Java": 300, "Kotlin": 100}"""))
        assertEquals("Java", b.first().language)
        assertEquals(75f, b.first().percent, 0.01f)
    }

    @Test
    fun parseNotificationsCountAndThread() {
        val c = Parsers.notificationCount(obj("""{"total_count":4,"notification_count":1,"message_count":3}"""))
        assertEquals(1, c.unread)
        assertEquals(4, c.total)
        assertEquals(3, c.messages)
        val t = Parsers.notificationThread(obj("""
            {
              "id": 123, "unread": true, "type": "Issue", "updated_at": "2026-12-23T10:00:00+08:00",
              "html_url": "https://gitee.com/owner/repo/issues/I123",
              "actor": {"login": "bob", "avatar_url": "https://a"},
              "repository": {"full_name": "owner/repo", "html_url": "https://gitee.com/owner/repo"},
              "subject": {"title": "bug title", "url": "https://gitee.com/api/v5/repos/owner/repo/issues/I123", "type": "Issue"}
            }
        """.trimIndent()))
        assertEquals("123", t.id)
        assertTrue(t.unread)
        assertEquals("owner/repo", t.repoFullName)
        assertEquals("bug title", t.subjectTitle)
        assertEquals("Issue", t.typeLabel)
        assertEquals("bob", t.actorLogin)
        val paged = obj("""{"total_count":0,"list":[]}""")
        assertEquals(0, paged["total_count"]!!.let { (it as JsonPrimitive).content.toInt() })
        assertNull(Parsers.repoNameFromUrl("https://gitee.com/foo"))
        assertEquals("a/b", Parsers.repoNameFromUrl("https://gitee.com/a/b/pulls/12"))
    }

    @Test
    fun parseCommitDetailWithStringStats() {
        val c = Parsers.commit(obj("""
            {
              "sha": "abcdef1234567", "html_url": "https://gitee.com/o/r/commit/abcdef1234567",
              "commit": {"message": "fix: title\n\nbody line", "author": {"name": "A", "email": "a@x", "date": "2026-04-27T15:58:51+08:00"}},
              "author": {"login": "alice", "avatar_url": "https://a"},
              "parents": [{"sha": "p1"}],
              "stats": {"additions": 5, "deletions": 1, "total": 6},
              "files": [{"filename": "a.kt", "status": "modified", "additions": "2", "deletions": "1", "patch": "@@ -1 +1 @@\n-a\n+b"}]
            }
        """.trimIndent()))
        assertEquals("fix: title", c.title)
        assertEquals("abcdef1", c.shortSha)
        assertEquals("alice", c.authorLogin)
        assertEquals(listOf("p1"), c.parentShas)
        assertEquals(2, c.files.first().additions)
        assertEquals(1, c.deletions)
        assertTrue(c.files.first().patch!!.contains("+b"))
    }

    @Test
    fun markdownParserHandlesCommonBlocks() {
        val md = """
            # Title

            Paragraph with **bold** text.

            ```kotlin
            fun main() = println("hi")
            ```

            - [x] done
            - [ ] todo

            > quoted **text**

            | A | B |
            | --- | ---: |
            | 1 | 2 |

            ![alt](img/a.png)
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 1 && it.text == "Title" })
        assertTrue(blocks.any { it is MdBlock.Code && it.language == "kotlin" && it.code.contains("fun main") })
        val list = blocks.filterIsInstance<MdBlock.ListBlock>().first()
        assertEquals(2, list.items.size)
        assertEquals(true, list.items[0].checked)
        assertEquals(false, list.items[1].checked)
        assertTrue(blocks.any { it is MdBlock.Quote })
        val table = blocks.filterIsInstance<MdBlock.Table>().first()
        assertEquals(listOf("A", "B"), table.headers)
        assertEquals(listOf("1", "2"), table.rows.first())
        assertEquals(listOf(0, 2), table.alignments)
        val img = blocks.filterIsInstance<MdBlock.Image>().first()
        assertEquals("img/a.png", img.url)
    }

    @Test
    fun normalizeHtmlConvertsGiteeCommentsSafely() {
        val html = """<p>感谢提交 <a href="https://gitee.com/x">链接</a><br/>第二行</p><script>alert(1)</script>"""
        val md = MarkdownParser.normalizeHtml(html)
        assertTrue(md.contains("[链接](https://gitee.com/x)"))
        assertFalse(md.contains("<script"))
        assertFalse(md.contains("alert(1)"))
        assertTrue(md.contains("第二行"))
    }

    @Test
    fun repoLinkAndImageResolution() {
        val r = Repo(fullName = "o/r", owner = "o", name = "r", htmlUrl = "https://gitee.com/o/r", defaultBranch = "master")
        assertEquals("https://gitee.com/o/r/blob/master/docs/a.md", resolveRepoLink(r, "master", "docs", "a.md"))
        assertEquals("https://gitee.com/o/r/blob/master/b.md", resolveRepoLink(r, "master", "docs", "../b.md"))
        assertEquals("https://example.com/x", resolveRepoLink(r, "master", "", "https://example.com/x"))
        assertEquals("https://gitee.com/o/r/raw/master/docs/img.png", resolveRepoImage(r, "master", "docs", "img.png"))
        assertEquals("img/a.png", normalizeRelativePath("docs", "./img/a.png").removePrefix("docs/"))
    }

    @Test
    fun reopenedPullWithHistoricalClosedAtStaysOpen() {
        val p = Parsers.pull(obj("""
            {"number": 1493, "state": "open", "title": "reopened", "closed_at": "2026-11-23T09:55:48+08:00", "merged_at": null,
             "base": {"ref": "master", "repo": {"full_name": "o/r"}}}
        """.trimIndent()))
        assertTrue(p.isOpen)
        assertFalse(p.isClosed)
        assertEquals("open", p.statusKey)
        val merged = Parsers.pull(obj("""{"number": 1, "state": "merged", "merged_at": "2026-01-01T00:00:00+08:00"}"""))
        assertEquals("merged", merged.statusKey)
        val closed = Parsers.pull(obj("""{"number": 2, "state": "closed", "closed_at": "2026-01-01T00:00:00+08:00"}"""))
        assertEquals("closed", closed.statusKey)
    }

    @Test
    fun prFilePatchObjectIsParsed() {
        val f = Parsers.commitFile(obj("""
            {
              "sha": "abc", "filename": null, "status": null, "additions": "1", "deletions": "3",
              "patch": {"diff": "@@ -1 +1 @@\n-a\n+b", "new_path": "src/A.java", "old_path": "src/A.java",
                        "new_file": false, "renamed_file": false, "deleted_file": false, "too_large": false}
            }
        """.trimIndent()))
        assertEquals("src/A.java", f.filename)
        assertEquals("modified", f.status)
        assertEquals(1, f.additions)
        assertEquals(3, f.deletions)
        assertTrue(f.patch!!.contains("+b"))
        val stringPatch = Parsers.commitFile(obj("""{"filename": "README.md", "status": "modified", "patch": "@@ -1 +1 @@"}"""))
        assertEquals("@@ -1 +1 @@", stringPatch.patch)
        val binary = Parsers.commitFile(obj("""{"filename": "a.png", "patch": {"diff": "", "too_large": true}}"""))
        assertNull(binary.patch)
    }

    @Test
    fun htmlLinkedImagesBecomeMarkdownImages() {
        val html = """<p align="center"><a href="https://hutool.cn/"><img src="https://x/logo.jpg" alt="logo" width="45%"></a></p><p><strong>Bold</strong> and <a href="https://y">site</a></p>"""
        val md = MarkdownParser.normalizeHtml(html)
        assertTrue(md.contains("![logo](https://x/logo.jpg)"))
        assertFalse(md.contains("[!["))
        assertTrue(md.contains("**Bold**"))
        assertTrue(md.contains("[site](https://y)"))
        val blocks = MarkdownParser.parse(html)
        assertTrue(blocks.any { it is MdBlock.Image && it.url == "https://x/logo.jpg" })
    }

    @Test
    fun svgSnifferAndScaling() {
        assertTrue(SvgSniffer.looksLikeSvg("""<?xml version="1.0" encoding="UTF-8"?>
            <svg xmlns="http://www.w3.org/2000/svg" width="78" height="20"></svg>""".trimIndent().toByteArray()))
        assertTrue(SvgSniffer.looksLikeSvg("""<svg width="10" height="10"/>""".toByteArray()))
        assertFalse(SvgSniffer.looksLikeSvg("""<html><body>no</body></html>""".toByteArray()))
        assertFalse(SvgSniffer.looksLikeSvg(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))

        assertEquals(195 to 50, SvgSniffer.scaleDimensions(78f, 20f, 2.5f, 1600))
        val (w, h) = SvgSniffer.scaleDimensions(2000f, 1000f, 2.5f, 1600)
        assertEquals(1600, w)
        assertEquals(800, h)
        assertEquals(750 to 375, SvgSniffer.scaleDimensions(0f, 0f, 2.5f, 1600))
    }
}
