package com.dsh.giteelite.navigation

import java.net.URLDecoder

/** 应用内自定义 scheme（giteelite://）与 Gitee 网页链接 / 分享文本的解析结果。 */
sealed interface DeepLink {
    data class Repo(val owner: String, val repo: String) : DeepLink
    data class User(val login: String) : DeepLink
    data class Issue(val owner: String, val repo: String, val number: String) : DeepLink
    data class Pull(val owner: String, val repo: String, val number: Int) : DeepLink
    data class Commit(val owner: String, val repo: String, val sha: String) : DeepLink
    data class File(val owner: String, val repo: String, val ref: String, val path: String) : DeepLink
    data class Search(val query: String?) : DeepLink
    data class Local(val page: String) : DeepLink
    data object Notifications : DeepLink
    data class OAuthCallback(val code: String?, val state: String?, val error: String?) : DeepLink
}

object DeepLinkParser {
    private val URL_REGEX = Regex("https?://[^\\s<>\"'，。；！？）】]+")
    private val GITEE_HOSTS = setOf("gitee.com", "www.gitee.com", "m.gitee.com")

    fun extractFromSharedText(text: String): DeepLink? {
        val trimmed = text.trim()
        if (trimmed.startsWith("giteelite://")) return parse(trimmed.substringBefore(' ').substringBefore('\n').substringBefore('\t'))
        URL_REGEX.find(trimmed)?.value?.trimEnd('.', ',', ')', ']', '。', '，')?.let { url ->
            parse(url)?.let { return it }
        }
        return null
    }

    fun parse(raw: String): DeepLink? {
        val uri = raw.trim()
        if (uri.isBlank()) return null
        val scheme = uri.substringBefore(':', "").lowercase()
        return when (scheme) {
            "giteelite" -> parseCustom(uri)
            "http", "https" -> parseGiteeWeb(uri)
            else -> null
        }
    }

    private fun parseCustom(uri: String): DeepLink? {
        val rest = uri.removePrefix("giteelite://").substringBefore('#')
        val body = rest.substringBefore('?')
        val query = parseQuery(rest.substringAfter('?', ""))
        val parts = body.split('/').filter { it.isNotBlank() }.map { decode(it) }
        if (parts.isEmpty()) return null
        return when (parts[0].lowercase()) {
            "repo" -> if (parts.size >= 3) DeepLink.Repo(parts[1], parts[2].removeSuffix(".git")) else null
            "user" -> if (parts.size >= 2) DeepLink.User(parts[1]) else null
            "issue" -> if (parts.size >= 4) DeepLink.Issue(parts[1], parts[2], parts[3]) else null
            "pull", "pulls" -> if (parts.size >= 4) parts[3].toIntOrNull()?.let { DeepLink.Pull(parts[1], parts[2], it) } else null
            "commit", "commits" -> if (parts.size >= 4) DeepLink.Commit(parts[1], parts[2], parts[3]) else null
            "file", "blob" -> if (parts.size >= 4) {
                val ref = parts[3]
                val path = parts.drop(4).joinToString("/")
                if (path.isNotBlank()) DeepLink.File(parts[1], parts[2], ref, path) else DeepLink.Repo(parts[1], parts[2])
            } else null
            "notifications", "notification", "inbox" -> DeepLink.Notifications
            "search" -> DeepLink.Search(query["q"]?.takeIf { it.isNotBlank() })
            "bookmarks" -> DeepLink.Local("bookmarks")
            "history" -> DeepLink.Local("history")
            "myrepos" -> DeepLink.Local("myrepos")
            "settings" -> DeepLink.Local("settings")
            "me", "profile" -> DeepLink.Local("me")
            "oauth" -> {
                val isCallback = body.lowercase().contains("callback")
                if (isCallback) DeepLink.OAuthCallback(query["code"], query["state"], query["error"])
                else null
            }
            else -> null
        }
    }

    private fun parseGiteeWeb(uri: String): DeepLink? {
        val withoutScheme = uri.substringAfter("://")
        val host = withoutScheme.substringBefore('/').substringBefore('?').lowercase().substringBefore(':')
        if (host !in GITEE_HOSTS) return null
        val pathAndQuery = withoutScheme.substringAfter('/', "")
        val path = pathAndQuery.substringBefore('?').substringBefore('#')
        val query = parseQuery(pathAndQuery.substringAfter('?', "").substringBefore('#'))
        val segs = path.split('/').filter { it.isNotBlank() }.map { decode(it).removeSuffix(".git") }
        if (segs.isEmpty()) return null
        val reserved = setOf("explore", "search", "login", "signup", "notifications", "dashboard", "settings", "organizations", "enterprises", "help", "about", "pricing")
        if (segs[0].lowercase() in reserved) {
            return when (segs[0].lowercase()) {
                "search" -> DeepLink.Search(query["q"]?.takeIf { it.isNotBlank() })
                "notifications" -> DeepLink.Notifications
                else -> null
            }
        }
        if (segs[0].equals("api", true) && segs.size >= 5 && segs[1].equals("v5", true) && segs[2].equals("repos", true)) {
            val owner = segs[3]
            val repo = segs[4]
            return when {
                segs.size >= 7 && segs[5] == "issues" -> DeepLink.Issue(owner, repo, segs[6])
                segs.size >= 7 && (segs[5] == "pulls" || segs[5] == "pull") -> segs[6].toIntOrNull()?.let { DeepLink.Pull(owner, repo, it) }
                segs.size >= 7 && segs[5].startsWith("commit") -> DeepLink.Commit(owner, repo, segs[6])
                else -> DeepLink.Repo(owner, repo)
            }
        }
        if (segs.size == 1) return DeepLink.User(segs[0])
        val owner = segs[0]
        val repo = segs[1]
        if (segs.size == 2) return DeepLink.Repo(owner, repo)
        return when (segs[2].lowercase()) {
            "issues", "issue" -> if (segs.size >= 4) DeepLink.Issue(owner, repo, segs[3]) else DeepLink.Repo(owner, repo)
            "pulls", "pull", "merge_requests" -> if (segs.size >= 4) segs[3].toIntOrNull()?.let { DeepLink.Pull(owner, repo, it) } ?: DeepLink.Repo(owner, repo) else DeepLink.Repo(owner, repo)
            "commit", "commits" -> if (segs.size >= 4) DeepLink.Commit(owner, repo, segs[3]) else DeepLink.Repo(owner, repo)
            "blob", "raw", "tree" -> if (segs.size >= 5) {
                DeepLink.File(owner, repo, segs[3], segs.drop(4).joinToString("/"))
            } else DeepLink.Repo(owner, repo)
            "releases", "tags", "branches", "wiki" -> DeepLink.Repo(owner, repo)
            else -> DeepLink.Repo(owner, repo)
        }
    }

    private fun parseQuery(q: String): Map<String, String> {
        if (q.isBlank()) return emptyMap()
        return q.split('&').mapNotNull { pair ->
            if (!pair.contains('=')) return@mapNotNull null
            val k = decode(pair.substringBefore('='))
            val v = decode(pair.substringAfter('='))
            k to v
        }.toMap()
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Exception) {
        s
    }
}
