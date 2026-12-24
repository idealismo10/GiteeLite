package com.dsh.giteelite.core.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

val AppJson: Json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

fun String?.orEmptyStr(): String = this ?: ""

fun JsonObject.str(key: String): String? {
    val e = get(key) ?: return null
    if (e is JsonNull) return null
    if (e is JsonPrimitive) return e.content
    return null
}

fun JsonObject.strOr(key: String, default: String): String = str(key) ?: default

fun JsonObject.int(key: String): Int? {
    val e = get(key) ?: return null
    if (e is JsonNull) return null
    if (e is JsonPrimitive) return e.intOrNull ?: e.content.toIntOrNull()
    return null
}

fun JsonObject.long(key: String): Long? {
    val e = get(key) ?: return null
    if (e is JsonNull) return null
    if (e is JsonPrimitive) return e.longOrNull ?: e.content.toLongOrNull()
    return null
}

fun JsonObject.bool(key: String): Boolean? {
    val e = get(key) ?: return null
    if (e is JsonPrimitive) {
        return when (e.content.lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
    }
    return null
}

fun JsonObject.obj(key: String): JsonObject? = (get(key) as? JsonObject)

fun JsonObject.arr(key: String): JsonArray? = (get(key) as? JsonArray)

fun JsonElement?.asObjOrNull(): JsonObject? = this as? JsonObject
fun JsonElement?.asArrOrNull(): JsonArray? = this as? JsonArray

fun JsonArray.objects(): List<JsonObject> = filterIsInstance<JsonObject>()

fun parseTimeOrNull(s: String?): java.time.OffsetDateTime? {
    if (s.isNullOrBlank()) return null
    val t = s.trim()
    // Gitee /search/repos 返回 "yyyy-MM-dd HH:mm:ss"（北京时间，无时区）
    if (t.length >= 19 && t[10] == ' ' && !t.contains('T')) {
        try {
            return java.time.OffsetDateTime.parse(t.replace(' ', 'T') + "+08:00")
        } catch (_: Exception) { }
    }
    return try {
        java.time.OffsetDateTime.parse(t)
    } catch (_: Exception) {
        try {
            java.time.Instant.parse(t).atOffset(java.time.ZoneOffset.UTC)
        } catch (_: Exception) {
            null
        }
    }
}

object Parsers {
    fun repoNameFromUrl(url: String): String? {
        val m = Regex("gitee\\.com/([^/]+)/([^/#?]+)/(?:issues|pulls)/([^/#?]+)").find(url) ?: return null
        return m.groupValues[1] + "/" + m.groupValues[2].removeSuffix(".git")
    }

    fun user(o: JsonObject): User = User(
        id = o.long("id") ?: 0,
        login = o.str("login") ?: o.str("username") ?: "",
        name = o.strOr("name", ""),
        avatarUrl = o.strOr("avatar_url", ""),
        email = o.str("email"),
        bio = o.strOr("bio", ""),
        htmlUrl = o.strOr("html_url", ""),
        followers = o.int("followers") ?: 0,
        following = o.int("following") ?: 0,
        publicRepos = o.int("public_repos") ?: 0,
        company = o.str("company"),
        location = o.str("location"),
        blog = o.str("blog"),
    )

    fun repo(o: JsonObject): Repo {
        val ns = o.obj("namespace")
        val ownerObj = o.obj("owner")
        val explicitOwner = o.str("owner")?.takeIf { it.isNotBlank() }
        // 兼容两种形状：标准 repo（full_name/namespace/owner 对象）与 /search/repos（owner/path/title/url/stars/forks）
        val fullName = o.str("full_name")
            ?: if (explicitOwner != null) {
                val namePart = o.str("path") ?: o.str("name") ?: o.str("title")?.substringAfter('/', "")
                if (!namePart.isNullOrBlank()) "$explicitOwner/${namePart.trimStart('/')}" else o.str("title") ?: ""
            } else {
                o.str("title")?.takeIf { it.contains('/') } ?: o.str("path") ?: ""
            }
        // 路由与展示以 full_name 前缀为准：部分仓库的 namespace.path 是历史命名空间（如 dromara/hutool）。
        val owner = fullName.substringBefore('/', "").takeIf { it.isNotBlank() }
            ?: ns?.str("path")?.takeIf { it.isNotBlank() }
            ?: ownerObj?.str("login")?.takeIf { it.isNotBlank() }
            ?: explicitOwner ?: ""
        val rawHtml = (o.str("html_url") ?: o.str("url") ?: "")
            .let { if (it.contains("/api/v5/repos/")) it.replace("/api/v5/repos/", "/") else it }
        val webHtml = rawHtml.trimEnd('/').removeSuffix(".git")
        val license = when (val l = o.get("license")) {
            is JsonPrimitive -> l.content
            is JsonObject -> l.str("name") ?: l.str("key")
            else -> null
        }?.takeIf { it.isNotBlank() && !it.equals("null", true) }
        val topics = o.arr("topics")?.mapNotNull { (it as? JsonPrimitive)?.content }
            ?: o.str("topics")?.split(',')?.map { it.trim() }?.filter { it.isNotBlank() }
            ?: emptyList()
        val cloneUrl = o.str("clone_url") ?: webHtml.ifBlank { "https://gitee.com/$fullName" }.let { "$it.git" }
        val sshUrl = o.str("ssh_url") ?: "git@gitee.com:$fullName.git"
        return Repo(
            id = o.long("id") ?: 0,
            fullName = fullName,
            owner = owner.ifBlank { fullName.substringBefore('/') },
            ownerName = ns?.str("name") ?: ownerObj?.str("name") ?: owner,
            ownerAvatar = ownerObj?.strOr("avatar_url", "") ?: o.strOr("avatar_url", ""),
            name = o.str("name") ?: fullName.substringAfter('/', fullName),
            description = o.strOr("description", ""),
            htmlUrl = webHtml,
            defaultBranch = o.strOr("default_branch", "master"),
            isPrivate = o.bool("private") ?: false,
            fork = o.bool("fork") ?: false,
            stars = o.int("stargazers_count") ?: o.int("stars") ?: 0,
            forks = o.int("forks_count") ?: o.int("forks") ?: 0,
            watchers = o.int("watchers_count") ?: 0,
            openIssues = o.int("open_issues_count") ?: 0,
            language = o.str("language")?.takeIf { it.isNotBlank() }
                ?: o.arr("languages")?.firstOrNull()?.let { (it as? JsonPrimitive)?.content }?.takeIf { it.isNotBlank() },
            pushedAt = o.str("pushed_at") ?: o.str("last_push_at"),
            updatedAt = o.str("updated_at"),
            createdAt = o.str("created_at"),
            license = license,
            homepage = o.str("homepage")?.takeIf { it.isNotBlank() },
            sshUrl = sshUrl,
            cloneUrl = cloneUrl,
            topics = topics,
        )
    }

    fun contentItem(o: JsonObject): ContentItem = ContentItem(
        name = o.strOr("name", ""),
        path = o.strOr("path", ""),
        type = o.strOr("type", "file"),
        size = o.long("size"),
        sha = o.strOr("sha", ""),
        htmlUrl = o.strOr("html_url", ""),
        downloadUrl = o.strOr("download_url", ""),
        isBinary = o.bool("is_binary") ?: false,
    )

    fun fileContent(o: JsonObject): FileContent = FileContent(
        name = o.strOr("name", ""),
        path = o.strOr("path", ""),
        size = o.long("size") ?: 0,
        encoding = o.strOr("encoding", ""),
        content = o.strOr("content", ""),
        htmlUrl = o.strOr("html_url", ""),
        downloadUrl = o.strOr("download_url", ""),
        sha = o.strOr("sha", ""),
    )

    fun commitFile(o: JsonObject): CommitFile {
        // 提交详情里 patch 是字符串；PR files 接口里 patch 是对象 {diff, old_path, new_path, too_large...}
        val patchObj = o.obj("patch")
        val patchText = o.str("patch") ?: patchObj?.str("diff") ?: patchObj?.str("patch") ?: patchObj?.str("text")
        val filename = o.str("filename") ?: patchObj?.str("new_path") ?: patchObj?.str("old_path") ?: o.strOr("name", "")
        val oldPath = o.str("previous_filename") ?: patchObj?.str("old_path")?.takeIf { it.isNotBlank() && it != filename }
        val status = o.str("status") ?: when {
            patchObj?.bool("new_file") == true -> "added"
            patchObj?.bool("deleted_file") == true -> "deleted"
            patchObj?.bool("renamed_file") == true -> "renamed"
            else -> "modified"
        }
        return CommitFile(
            filename = filename,
            previousFilename = oldPath,
            status = status,
            additions = o.int("additions") ?: 0,
            deletions = o.int("deletions") ?: 0,
            changes = o.int("changes") ?: 0,
            patch = patchText?.takeIf { it.isNotBlank() },
            blobUrl = o.strOr("blob_url", ""),
            rawUrl = o.strOr("raw_url", ""),
        )
    }

    fun commit(o: JsonObject): Commit {
        val c = o.obj("commit")
        val a = c?.obj("author")
        val committer = c?.obj("committer")
        val user = o.obj("author")
        val files = o.arr("files")?.objects()?.map { commitFile(it) } ?: emptyList()
        val stats = o.obj("stats")
        val parents = o.arr("parents")?.objects()?.mapNotNull { it.str("sha") } ?: emptyList()
        return Commit(
            sha = o.strOr("sha", ""),
            message = c?.strOr("message", "") ?: o.strOr("message", ""),
            authorName = a?.strOr("name", "") ?: user?.strOr("name", "") ?: "",
            authorEmail = a?.strOr("email", "") ?: "",
            authoredAt = a?.str("date") ?: o.str("authored_date"),
            authorLogin = user?.str("login"),
            authorAvatar = user?.strOr("avatar_url", "") ?: "",
            committerName = committer?.strOr("name", "") ?: "",
            committedAt = committer?.str("date"),
            htmlUrl = o.strOr("html_url", ""),
            parentShas = parents,
            files = files,
            additions = stats?.int("additions") ?: files.sumOf { it.additions },
            deletions = stats?.int("deletions") ?: files.sumOf { it.deletions },
            truncated = o.bool("truncated") ?: false,
        )
    }

    fun label(o: JsonObject): Label = Label(o.strOr("name", ""), o.strOr("color", ""))

    fun issue(o: JsonObject): Issue = Issue(
        number = o.str("number") ?: o.str("iid") ?: o.str("id") ?: "",
        title = o.strOr("title", ""),
        state = o.strOr("state", "open"),
        body = o.strOr("body", ""),
        userLogin = o.obj("user")?.strOr("login", "") ?: "",
        userAvatar = o.obj("user")?.strOr("avatar_url", "") ?: "",
        labels = o.arr("labels")?.objects()?.map { label(it) } ?: emptyList(),
        comments = o.int("comments") ?: 0,
        createdAt = o.str("created_at"),
        updatedAt = o.str("updated_at"),
        htmlUrl = o.strOr("html_url", ""),
        isPullRequest = o.get("pull_request") is JsonObject,
        type = o.str("issue_type"),
        repoFullName = o.obj("repository")?.str("full_name")?.takeIf { it.isNotBlank() }
            ?: repoNameFromUrl(o.strOr("html_url", "")).orEmpty(),
    )

    fun comment(o: JsonObject): Comment = Comment(
        id = o.str("id") ?: "",
        body = o.strOr("body", ""),
        userLogin = o.obj("user")?.strOr("login", "") ?: "",
        userAvatar = o.obj("user")?.strOr("avatar_url", "") ?: "",
        createdAt = o.str("created_at"),
        updatedAt = o.str("updated_at"),
        htmlUrl = o.strOr("html_url", ""),
    )

    fun pull(o: JsonObject): Pull {
        val head = o.obj("head")
        val base = o.obj("base")
        return Pull(
            number = o.int("number") ?: (o.str("number")?.toIntOrNull() ?: 0),
            title = o.strOr("title", ""),
            state = o.strOr("state", "open"),
            mergedAt = o.str("merged_at"),
            body = o.strOr("body", ""),
            userLogin = o.obj("user")?.strOr("login", "") ?: "",
            userAvatar = o.obj("user")?.strOr("avatar_url", "") ?: "",
            labels = o.arr("labels")?.objects()?.map { label(it) } ?: emptyList(),
            comments = o.int("comments") ?: 0,
            createdAt = o.str("created_at"),
            updatedAt = o.str("updated_at"),
            closedAt = o.str("closed_at"),
            htmlUrl = o.strOr("html_url", ""),
            headRef = head?.strOr("ref", "") ?: "",
            headSha = head?.strOr("sha", "") ?: "",
            baseRef = base?.strOr("ref", "") ?: "",
            baseSha = base?.strOr("sha", "") ?: "",
            draft = o.bool("draft") ?: false,
            mergeable = o.bool("mergeable"),
            additions = o.int("additions"),
            deletions = o.int("deletions"),
            changedFiles = o.int("changed_files"),
            repoFullName = base?.obj("repo")?.str("full_name")?.takeIf { it.isNotBlank() }
                ?: head?.obj("repo")?.str("full_name")?.takeIf { it.isNotBlank() }
                ?: repoNameFromUrl(o.strOr("html_url", "")).orEmpty(),
        )
    }

    fun notificationCount(o: JsonObject): NotificationCount = NotificationCount(
        unread = o.int("notification_count") ?: o.int("unread_count") ?: o.int("total_count") ?: 0,
        total = o.int("total_count") ?: 0,
        messages = o.int("message_count") ?: 0,
    )

    fun notificationThread(o: JsonObject): NotificationThread {
        val subject = o.obj("subject")
        val repo = o.obj("repository")
        val actor = o.obj("actor") ?: o.obj("user")
        var repoFull = repo?.strOr("full_name", "") ?: ""
        val title = subject?.str("title")?.takeIf { it.isNotBlank() } ?: o.str("content") ?: o.strOr("title", "")
        val subjectUrl = subject?.strOr("url", "") ?: o.strOr("subject_url", "") ?: o.strOr("url", "")
        var htmlUrl = o.strOr("html_url", "")
        if (repoFull.isBlank() && htmlUrl.isNotBlank()) {
            val m = Regex("gitee\\.com/([^/]+/[^/#?]+)").find(htmlUrl)
            if (m != null) repoFull = m.groupValues[1].removeSuffix(".git")
        }
        if (htmlUrl.isBlank() && subjectUrl.isNotBlank()) htmlUrl = subjectUrl
        val repoHtml = repo?.strOr("html_url", "")?.let { raw ->
            raw.removePrefix("https://gitee.com/api/v5/repos/").let { if (raw.contains("/api/v5/")) "https://gitee.com/$repoFull" else raw.trimEnd('/').removeSuffix(".git") }
        } ?: if (repoFull.isNotBlank()) "https://gitee.com/$repoFull" else ""
        val id = o.str("id") ?: o.str("thread_id") ?: ""
        return NotificationThread(
            id = id,
            repoFullName = repoFull,
            repoHtmlUrl = repoHtml,
            subjectTitle = title,
            subjectType = subject?.strOr("type", "") ?: o.strOr("type", ""),
            subjectUrl = subjectUrl,
            unread = o.bool("unread") ?: false,
            reason = o.strOr("reason", ""),
            updatedAt = o.str("updated_at") ?: o.str("last_read_at"),
            createdAt = o.str("created_at"),
            lastReadAt = o.str("last_read_at"),
            htmlUrl = htmlUrl,
            actorLogin = actor?.strOr("login", "") ?: "",
            actorAvatar = actor?.strOr("avatar_url", "") ?: "",
        )
    }

    fun release(o: JsonObject): Release = Release(
        id = o.long("id") ?: 0,
        tagName = o.strOr("tag_name", ""),
        name = o.strOr("name", ""),
        body = o.strOr("body", ""),
        htmlUrl = o.strOr("html_url", ""),
        createdAt = o.str("created_at"),
        publishedAt = o.str("published_at") ?: o.str("released_at"),
        prerelease = o.bool("prerelease") ?: false,
        authorLogin = o.obj("author")?.strOr("login", "") ?: "",
        assets = o.arr("assets")?.objects()?.map {
            ReleaseAsset(it.strOr("name", ""), it.strOr("browser_download_url", it.strOr("download_url", "")), it.long("size") ?: 0)
        } ?: emptyList(),
    )

    fun contributor(o: JsonObject): Contributor = Contributor(
        name = o.strOr("name", o.strOr("login", "")),
        email = o.strOr("email", ""),
        contributions = o.int("contributions") ?: 0,
        avatarUrl = o.strOr("avatar_url", ""),
        htmlUrl = o.strOr("html_url", ""),
    )

    fun languages(root: JsonElement): List<LanguageStat> {
        val arr = when (root) {
            is JsonObject -> root.arr("languages")
            is JsonArray -> root
            else -> null
        }
        if (arr != null) {
            return arr.objects().map {
                LanguageStat(
                    language = it.strOr("language", it.strOr("name", "未知")),
                    color = it.strOr("color", ""),
                    percent = (it.get("percent")?.let { p -> (p as? JsonPrimitive)?.content?.toFloatOrNull() }) ?: 0f,
                    bytes = it.long("bytes") ?: 0,
                )
            }
        }
        // 兼容 { "Kotlin": 12345, ... } 形式
        if (root is JsonObject) {
            val entries = root.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.toLongOrNull()?.let { k to it } }
            val total = entries.sumOf { it.second }.coerceAtLeast(1)
            return entries.sortedByDescending { it.second }.map { (k, v) ->
                LanguageStat(k, "", v * 100f / total, v)
            }
        }
        return emptyList()
    }

    fun branch(o: JsonObject): Branch = Branch(o.strOr("name", ""), o.obj("commit")?.strOr("sha", "") ?: "")

    fun tag(o: JsonObject): Tag = Tag(o.strOr("name", ""), o.obj("commit")?.strOr("sha", "") ?: "", o.obj("commit")?.str("date"))
}
