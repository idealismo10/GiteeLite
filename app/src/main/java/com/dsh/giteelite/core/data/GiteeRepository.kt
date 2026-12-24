package com.dsh.giteelite.core.data

import android.util.Base64
import com.dsh.giteelite.core.model.Branch
import com.dsh.giteelite.core.model.Comment
import com.dsh.giteelite.core.model.Commit
import com.dsh.giteelite.core.model.CommitFile
import com.dsh.giteelite.core.model.Contributor
import com.dsh.giteelite.core.model.FileContent
import com.dsh.giteelite.core.model.Issue
import com.dsh.giteelite.core.model.LanguageStat
import com.dsh.giteelite.core.model.NotificationCount
import com.dsh.giteelite.core.model.NotificationThread
import com.dsh.giteelite.core.model.Paged
import com.dsh.giteelite.core.model.Parsers
import com.dsh.giteelite.core.model.Pull
import com.dsh.giteelite.core.model.Release
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.SearchResult
import com.dsh.giteelite.core.model.Tag
import com.dsh.giteelite.core.model.User
import com.dsh.giteelite.core.model.asArrOrNull
import com.dsh.giteelite.core.model.asObjOrNull
import com.dsh.giteelite.core.model.objects
import com.dsh.giteelite.core.model.sortReleasesNewestFirst
import com.dsh.giteelite.core.model.str
import com.dsh.giteelite.core.model.strOr
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.network.GiteeApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder

data class Cached<T>(val value: T, val isStale: Boolean = false, val savedAt: Long = 0)

sealed interface ContentsResult {
    data class Directory(val items: List<com.dsh.giteelite.core.model.ContentItem>) : ContentsResult
    data class File(val file: FileContent) : ContentsResult
}

enum class NotificationFilter(val key: String, val label: String) {
    ALL("all", "全部"), UNREAD("unread", "未读"), PARTICIPATING("participating", "参与")
}

enum class SearchType(val key: String, val label: String) {
    REPOS("repos", "仓库"), USERS("users", "用户"), ISSUES("issues", "Issue")
}

enum class RepoSort(val apiValue: String, val label: String) {
    BEST("", "最佳匹配"), STARS("stars_count", "Star 最多"), FORKS("forks_count", "Fork 最多"),
    WATCHES("watches_count", "Watch 最多"), RECENT("last_push_at", "最近推送"),
}

enum class UserSort(val apiValue: String, val label: String) {
    BEST("", "最佳匹配"), JOINED("joined_at", "注册时间"),
}

enum class IssueSort(val apiValue: String, val label: String) {
    BEST("", "最佳匹配"), CREATED("created_at", "创建时间"), UPDATED("last_push_at", "更新时间"), NOTES("notes_count", "评论数"),
}

enum class NotificationType(val apiValue: String?, val label: String) {
    ALL(null, "全部类型"), EVENT("event", "事件"), REFERER("referer", "@ 我"),
}

class GiteeRepository(private val api: GiteeApi, private val store: LocalStore) {

    companion object {
        const val PER_PAGE = 20
        private const val TTL_REPO = 30 * 60_000L
        private const val TTL_HOME = 5 * 60_000L
        private const val TTL_DETAIL = 5 * 60_000L
        private const val TTL_LONG = 60 * 60_000L
    }

    private val notifMem = mutableMapOf<String, Triple<Paged<NotificationThread>, Long, NotificationFilter>>()
    private val locallyRead = mutableSetOf<String>()
    private var countMem: Pair<NotificationCount, Long>? = null

    // ---------- 通用缓存 ----------
    private suspend fun cachedRaw(
        key: String,
        ttlMs: Long,
        force: Boolean,
        fetch: suspend () -> String,
    ): Cached<String> = withContext(Dispatchers.IO) {
        val disk = store.cacheGet(key)
        val now = System.currentTimeMillis()
        if (!force && disk != null && now - disk.savedAt < ttlMs) {
            return@withContext Cached(disk.raw, isStale = false, savedAt = disk.savedAt)
        }
        try {
            val raw = fetch()
            store.cachePut(key, raw)
            Cached(raw, isStale = false, savedAt = now)
        } catch (e: ApiException) {
            if (disk != null) Cached(disk.raw, isStale = true, savedAt = disk.savedAt) else throw e
        }
    }

    private fun parse(raw: String): JsonElement = try {
        com.dsh.giteelite.core.model.AppJson.parseToJsonElement(raw)
    } catch (e: Exception) {
        throw ApiException(0, "返回数据格式异常", e.message)
    }

    private suspend fun <T> cached(
        key: String, ttlMs: Long, force: Boolean, parse: (JsonElement) -> T, fetch: suspend () -> String,
    ): Cached<T> = withContext(Dispatchers.IO) {
        val raw = cachedRaw(key, ttlMs, force, fetch)
        try {
            Cached(parse(parse(raw.value)), raw.isStale, raw.savedAt)
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            // 解析失败尝试磁盘旧数据
            val disk = store.cacheGet(key)
            if (disk != null && disk.raw != raw.value) {
                runCatching { parse(parse(disk.raw)) }.getOrNull()?.let { return@withContext Cached(it, true, disk.savedAt) }
            }
            throw ApiException(0, "返回数据格式异常", e.message)
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun encPath(p: String): String = p.split('/').joinToString("/") { enc(it) }
    private fun repoPath(owner: String, repo: String) = "/repos/${enc(owner)}/${enc(repo)}"
    private fun rp(fullName: String): Pair<String, String> {
        val parts = fullName.split('/', limit = 2)
        return parts[0] to parts.getOrElse(1) { "" }
    }

    private fun listOfObjects(el: JsonElement): List<JsonObject> = when (el) {
        is JsonArray -> el.objects()
        is JsonObject -> el["items"].asArrOrNull()?.objects() ?: el["list"].asArrOrNull()?.objects() ?: emptyList()
        else -> emptyList()
    }

    // ---------- 账号 ----------
    suspend fun me(force: Boolean = false): Cached<User> = cached("me", TTL_DETAIL, force, { root ->
        val o = root.asObjOrNull() ?: throw ApiException(0, "用户信息格式异常")
        Parsers.user(o)
    }) { api.getRaw("/user") }

    // ---------- 首页“我的工作” ----------
    suspend fun myIssues(state: String = "open", page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Issue>> =
        cached("user_issues_${state}_${page}_$perPage", TTL_HOME, force, { root ->
            val items = listOfObjects(root).map { Parsers.issue(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("/user/issues", mapOf("state" to state, "sort" to "updated", "direction" to "desc", "page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun myPulls(state: String = "all", page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Pull>> =
        cached("user_pulls_${state}_${page}_$perPage", TTL_HOME, force, { root ->
            val items = listOfObjects(root).map { Parsers.pull(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("/user/pulls", mapOf("state" to state, "page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun myRepos(page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Repo>> =
        cached("user_repos_${page}_$perPage", TTL_HOME, force, { root ->
            val items = listOfObjects(root).map { Parsers.repo(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("/user/repos", mapOf("visibility" to "all", "sort" to "updated", "direction" to "desc", "page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun mySubscriptions(page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Repo>> =
        cached("user_subs_${page}_$perPage", TTL_HOME, force, { root ->
            val items = listOfObjects(root).map { Parsers.repo(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("/user/subscriptions", mapOf("page" to page.toString(), "per_page" to perPage.toString())) }

    // ---------- 发现：精选仓库元数据 ----------
    suspend fun repo(owner: String, repo: String, force: Boolean = false): Cached<Repo> =
        cached("repo_${owner}_${repo}", TTL_REPO, force, { root ->
            Parsers.repo(root.asObjOrNull() ?: throw ApiException(0, "仓库信息格式异常"))
        }) { api.getRaw(repoPath(owner, repo)) }

    suspend fun repoByFullName(fullName: String, force: Boolean = false): Cached<Repo> {
        val (o, r) = rp(fullName)
        return repo(o, r, force)
    }

    // ---------- 搜索 ----------
    suspend fun search(
        type: SearchType, query: String, sort: RepoSort = RepoSort.BEST, language: String? = null,
        userSort: UserSort = UserSort.BEST,
        issueSort: IssueSort = IssueSort.BEST, issueState: String? = null, issueLabel: String? = null,
        issueAuthor: String? = null, issueAssignee: String? = null,
        page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = true,
    ): Cached<SearchResult> {
        val q = query.trim()
        if (q.isBlank()) return Cached(SearchResult())
        val filterKey = listOf(
            sort.apiValue, language.orEmpty(), userSort.apiValue, issueSort.apiValue,
            issueState.orEmpty(), issueLabel.orEmpty(), issueAuthor.orEmpty(), issueAssignee.orEmpty(),
        ).joinToString("_")
        val key = "search_${type.key}_${q}_${filterKey}_${page}_$perPage"
        return cached(key, 10 * 60_000L, force, { root ->
            val rootObj = root as? JsonObject
            val objs = if (type == SearchType.REPOS && rootObj != null && rootObj["data"] != null) {
                rootObj["data"].asArrOrNull()?.objects() ?: emptyList()
            } else listOfObjects(root)
            val total = rootObj?.let { (it["total_count"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }
            val hasMore = if (total != null) page * perPage < total else objs.size >= perPage
            when (type) {
                SearchType.REPOS -> SearchResult(repos = objs.map { Parsers.repo(it) }, totalCount = total, hasMore = hasMore)
                SearchType.USERS -> SearchResult(users = objs.map { Parsers.user(it) }, totalCount = total, hasMore = hasMore)
                SearchType.ISSUES -> SearchResult(issues = objs.map { Parsers.issue(it) }, totalCount = total, hasMore = hasMore)
            }
        }) {
            val params = mutableMapOf<String, String?>(
                "q" to q, "page" to page.toString(), "per_page" to perPage.toString(),
            )
            when (type) {
                SearchType.REPOS -> {
                    if (sort != RepoSort.BEST) {
                        params["sort"] = sort.apiValue
                        params["order"] = "desc"
                    }
                    if (!language.isNullOrBlank()) params["language"] = language
                    // Gitee 的 /search/repositories 目前恒返回 []；/search/repos 返回 {total_count,data} 可用
                    try {
                        api.getRaw("/search/repos", params)
                    } catch (e: ApiException) {
                        if (e.statusCode == 404) api.getRaw("/search/repositories", params) else throw e
                    }
                }
                SearchType.USERS -> {
                    if (userSort != UserSort.BEST) {
                        params["sort"] = userSort.apiValue
                        params["order"] = "desc"
                    }
                    api.getRaw("/search/users", params)
                }
                SearchType.ISSUES -> {
                    if (issueSort != IssueSort.BEST) {
                        params["sort"] = issueSort.apiValue
                        params["order"] = "desc"
                    }
                    if (!issueState.isNullOrBlank()) params["state"] = issueState
                    if (!issueLabel.isNullOrBlank()) params["label"] = issueLabel
                    if (!issueAuthor.isNullOrBlank()) params["author"] = issueAuthor
                    if (!issueAssignee.isNullOrBlank()) params["assignee"] = issueAssignee
                    api.getRaw("/search/issues", params)
                }
            }
        }
    }

    // ---------- 用户 ----------
    suspend fun user(username: String, force: Boolean = false): Cached<User> =
        cached("user_${username}", TTL_REPO, force, { root ->
            val o = root.asObjOrNull() ?: throw ApiException(0, "用户信息格式异常")
            if (o.str("login").isNullOrBlank() && o["message"] != null) throw ApiException(404, "用户不存在")
            Parsers.user(o)
        }) { api.getRaw("/users/${enc(username)}") }

    suspend fun userRepos(username: String, page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Repo>> =
        cached("user_repos_${username}_${page}_$perPage", TTL_DETAIL, force, { root ->
            val items = listOfObjects(root).map { Parsers.repo(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("/users/${enc(username)}/repos", mapOf("sort" to "updated", "direction" to "desc", "page" to page.toString(), "per_page" to perPage.toString())) }

    // ---------- 仓库：README / 内容 / 分支 / 标签 ----------
    suspend fun readme(owner: String, repo: String, ref: String? = null, force: Boolean = false): Cached<FileContent?> =
        cached("readme_${owner}_${repo}_${ref.orEmpty()}", TTL_REPO, force, { root ->
            if (root is JsonObject && root["content"] != null) Parsers.fileContent(root)
            else null
        }) {
            try {
                api.getRaw("${repoPath(owner, repo)}/readme", if (ref.isNullOrBlank()) emptyMap() else mapOf("ref" to ref))
            } catch (e: ApiException) {
                if (e.statusCode == 404) "{}" else throw e
            }
        }

    suspend fun contents(owner: String, repo: String, path: String = "", ref: String? = null, force: Boolean = false): Cached<ContentsResult> =
        cached("contents_${owner}_${repo}_${ref.orEmpty()}_${path}", TTL_HOME, force, { root ->
            when (root) {
                is JsonArray -> ContentsResult.Directory(root.objects().map { Parsers.contentItem(it) }.sortedWith(compareBy({ it.type != "dir" }, { it.name.lowercase() })))
                is JsonObject -> {
                    if (root["content"] != null || root["type"]?.let { it.toString().contains("file") } == true) ContentsResult.File(Parsers.fileContent(root))
                    else if (root["type"]?.toString()?.contains("dir") == true) ContentsResult.Directory(emptyList())
                    else ContentsResult.Directory(emptyList())
                }
                else -> ContentsResult.Directory(emptyList())
            }
        }) {
            val p = if (path.isBlank()) "" else "/${encPath(path)}"
            val params = if (ref.isNullOrBlank()) emptyMap() else mapOf("ref" to ref)
            api.getRaw("${repoPath(owner, repo)}/contents$p", params)
        }

    suspend fun branches(owner: String, repo: String, page: Int = 1, perPage: Int = 100, force: Boolean = false): Cached<Paged<Branch>> =
        cached("branches_${owner}_${repo}_${page}_$perPage", TTL_HOME, force, { root ->
            val items = listOfObjects(root).map { Parsers.branch(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/branches", mapOf("page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun tags(owner: String, repo: String, page: Int = 1, perPage: Int = 100, force: Boolean = false): Cached<Paged<Tag>> =
        cached("tags_${owner}_${repo}_${page}_$perPage", TTL_HOME, force, { root ->
            val items = listOfObjects(root).map { Parsers.tag(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/tags", mapOf("page" to page.toString(), "per_page" to perPage.toString())) }

    // ---------- 提交 ----------
    suspend fun commits(owner: String, repo: String, sha: String? = null, path: String? = null, page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Commit>> =
        cached("commits_${owner}_${repo}_${sha.orEmpty()}_${path.orEmpty()}_${page}_$perPage", TTL_DETAIL, force, { root ->
            val items = listOfObjects(root).map { Parsers.commit(it) }
            Paged(items, page, items.size >= perPage)
        }) {
            val params = mutableMapOf<String, String?>("page" to page.toString(), "per_page" to perPage.toString())
            if (!sha.isNullOrBlank()) params["sha"] = sha
            if (!path.isNullOrBlank()) params["path"] = path
            api.getRaw("${repoPath(owner, repo)}/commits", params)
        }

    suspend fun commit(owner: String, repo: String, sha: String, force: Boolean = false): Cached<Commit> =
        cached("commit_${owner}_${repo}_$sha", TTL_LONG, force, { root ->
            Parsers.commit(root.asObjOrNull() ?: throw ApiException(0, "提交信息格式异常"))
        }) { api.getRaw("${repoPath(owner, repo)}/commits/${enc(sha)}") }

    // ---------- Issue ----------
    suspend fun issues(owner: String, repo: String, state: String = "open", page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Issue>> =
        cached("issues_${owner}_${repo}_${state}_${page}_$perPage", TTL_DETAIL, force, { root ->
            val items = listOfObjects(root).map { Parsers.issue(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/issues", mapOf("state" to state, "sort" to "updated", "direction" to "desc", "page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun issue(owner: String, repo: String, number: String, force: Boolean = false): Cached<Issue> =
        cached("issue_${owner}_${repo}_$number", TTL_DETAIL, force, { root ->
            Parsers.issue(root.asObjOrNull() ?: throw ApiException(0, "Issue 信息格式异常"))
        }) { api.getRaw("${repoPath(owner, repo)}/issues/${enc(number)}") }

    suspend fun issueComments(owner: String, repo: String, number: String, page: Int = 1, perPage: Int = 30, force: Boolean = false): Cached<Paged<Comment>> =
        cached("issue_comments_${owner}_${repo}_${number}_${page}_$perPage", TTL_DETAIL, force, { root ->
            val items = listOfObjects(root).map { Parsers.comment(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/issues/${enc(number)}/comments", mapOf("page" to page.toString(), "per_page" to perPage.toString())) }

    // ---------- Pull Request ----------
    suspend fun pulls(owner: String, repo: String, state: String = "open", page: Int = 1, perPage: Int = PER_PAGE, force: Boolean = false): Cached<Paged<Pull>> =
        cached("pulls_${owner}_${repo}_${state}_${page}_$perPage", TTL_DETAIL, force, { root ->
            val items = listOfObjects(root).map { Parsers.pull(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/pulls", mapOf("state" to state, "sort" to "updated", "direction" to "desc", "page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun pull(owner: String, repo: String, number: Int, force: Boolean = false): Cached<Pull> =
        cached("pull_${owner}_${repo}_$number", TTL_DETAIL, force, { root ->
            Parsers.pull(root.asObjOrNull() ?: throw ApiException(0, "PR 信息格式异常"))
        }) { api.getRaw("${repoPath(owner, repo)}/pulls/$number") }

    suspend fun pullCommits(owner: String, repo: String, number: Int, force: Boolean = false): Cached<List<Commit>> =
        cached("pull_commits_${owner}_${repo}_$number", TTL_DETAIL, force, { root ->
            listOfObjects(root).map { Parsers.commit(it) }
        }) { fetchPagedRaw("${repoPath(owner, repo)}/pulls/$number/commits", maxItems = 250) }

    suspend fun pullFiles(owner: String, repo: String, number: Int, force: Boolean = false): Cached<List<CommitFile>> =
        cached("pull_files_${owner}_${repo}_$number", TTL_DETAIL, force, { root ->
            listOfObjects(root).map { Parsers.commitFile(it) }
        }) { fetchPagedRaw("${repoPath(owner, repo)}/pulls/$number/files", maxItems = 300) }

    suspend fun pullComments(owner: String, repo: String, number: Int, page: Int = 1, perPage: Int = 30, force: Boolean = false): Cached<Paged<Comment>> =
        cached("pull_comments_${owner}_${repo}_${number}_${page}_$perPage", TTL_DETAIL, force, { root ->
            val items = listOfObjects(root).map { Parsers.comment(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/pulls/$number/comments", mapOf("page" to page.toString(), "per_page" to perPage.toString())) }

    /** 分页抓取并把多个数组合并为一个 JSON 数组（PR commits 最多 250、files 最多 300）。 */
    private suspend fun fetchPagedRaw(path: String, maxItems: Int): String {
        val all = JsonArray(mutableListOf<JsonElement>())
        val collected = mutableListOf<JsonElement>()
        var page = 1
        val perPage = 100
        while (collected.size < maxItems && page <= 4) {
            val el = api.getJson(path, mapOf("page" to page.toString(), "per_page" to perPage.toString()))
            val arr = el as? JsonArray ?: break
            if (arr.isEmpty()) break
            collected.addAll(arr)
            if (arr.size < perPage) break
            page++
            delay(120)
        }
        return JsonArray(collected.take(maxItems)).toString()
    }

    // ---------- 仓库其他信息 ----------
    /**
     * 发布列表。Gitee 接口按创建时间从旧到新返回，且不支持倒序参数，
     * 因此抓全量分页后在本地按发布时间从新到旧排序。
     */
    suspend fun releases(owner: String, repo: String, force: Boolean = false, maxItems: Int = 300): Cached<List<Release>> =
        cached("releases_all_${owner}_${repo}_$maxItems", TTL_REPO, force, { root ->
            sortReleasesNewestFirst(listOfObjects(root).map { Parsers.release(it) })
        }) { fetchPagedRaw("${repoPath(owner, repo)}/releases", maxItems = maxItems) }

    suspend fun latestRelease(owner: String, repo: String, force: Boolean = false): Cached<Release?> =
        cached("release_latest_${owner}_${repo}", TTL_REPO, force, { root ->
            if (root is JsonObject && root["tag_name"] != null) Parsers.release(root) else null
        }) {
            try { api.getRaw("${repoPath(owner, repo)}/releases/latest") } catch (e: ApiException) { if (e.statusCode == 404) "{}" else throw e }
        }

    suspend fun contributors(owner: String, repo: String, page: Int = 1, perPage: Int = 30, force: Boolean = false): Cached<Paged<Contributor>> =
        cached("contributors_${owner}_${repo}_${page}_$perPage", TTL_LONG, force, { root ->
            val items = listOfObjects(root).map { Parsers.contributor(it) }
            Paged(items, page, items.size >= perPage)
        }) { api.getRaw("${repoPath(owner, repo)}/contributors", mapOf("page" to page.toString(), "per_page" to perPage.toString())) }

    suspend fun languages(owner: String, repo: String, force: Boolean = false): Cached<List<LanguageStat>> =
        cached("languages_${owner}_${repo}", TTL_LONG, force, { root -> Parsers.languages(root) }) {
            api.getRaw("${repoPath(owner, repo)}/languages")
        }

    // ---------- 通知 ----------
    suspend fun notificationCount(force: Boolean = false): Cached<NotificationCount> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val mem = countMem
        if (!force && mem != null && now - mem.second < 60_000) return@withContext Cached(mem.first)
        try {
            val raw = api.getRaw("/notifications/count")
            val count = Parsers.notificationCount(parse(raw).asObjOrNull() ?: throw ApiException(0, "通知计数格式异常"))
            countMem = count to now
            store.cachePut("notifications_count", raw)
            Cached(count)
        } catch (e: ApiException) {
            val disk = store.cacheGet("notifications_count")
            if (disk != null) {
                runCatching { Parsers.notificationCount(parse(disk.raw).asObjOrNull()!!) }.getOrNull()?.let { Cached(it, true, disk.savedAt) }
                    ?: throw e
            } else throw e
        }
    }

    fun updateCountLocally(unread: Int) {
        countMem?.let { (c, t) -> countMem = c.copy(unread = unread.coerceAtLeast(0)) to t }
    }

    suspend fun notifications(
        filter: NotificationFilter,
        type: NotificationType = NotificationType.ALL,
        page: Int = 1,
        perPage: Int = 30,
        force: Boolean = false,
    ): Cached<Paged<NotificationThread>> = withContext(Dispatchers.IO) {
        val key = "notifications_${filter.key}_${type.apiValue.orEmpty()}_${page}_$perPage"
        val now = System.currentTimeMillis()
        val mem = notifMem[key]
        if (!force && mem != null && now - mem.second < 60_000) {
            return@withContext Cached(mem.first)
        }
        fun applyLocal(items: List<NotificationThread>): List<NotificationThread> = items.map { t ->
            if (locallyRead.contains(t.id)) t.copy(unread = false) else t
        }
        try {
            val raw = api.getRaw("/notifications/threads", mapOf(
                "page" to page.toString(), "per_page" to perPage.toString(),
                "unread" to if (filter == NotificationFilter.UNREAD) "true" else null,
                "participating" to if (filter == NotificationFilter.PARTICIPATING) "true" else null,
                "type" to type.apiValue,
            ))
            val root = parse(raw)
            val objs = listOfObjects(root)
            val total = (root as? JsonObject)?.let { (it["total_count"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }
            val items = applyLocal(objs.map { Parsers.notificationThread(it) })
            val hasMore = if (total != null) page * perPage < total else items.size >= perPage
            val paged = Paged(items, page, hasMore)
            notifMem[key] = Triple(paged, now, filter)
            store.cachePut(key, raw)
            Cached(paged)
        } catch (e: ApiException) {
            val disk = store.cacheGet(key)
            if (disk != null) {
                runCatching {
                    val root = parse(disk.raw)
                    val items = applyLocal(listOfObjects(root).map { Parsers.notificationThread(it) })
                    val total = (root as? JsonObject)?.let { (it["total_count"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }
                    Cached(Paged(items, page, total?.let { page * perPage < it } ?: (items.size >= perPage)), true, disk.savedAt)
                }.getOrNull()?.let { return@withContext it }
            }
            throw e
        }
    }

    suspend fun notificationThread(id: String): Cached<NotificationThread> {
        val el = api.getJson("/notifications/threads/${enc(id)}")
        val o = el.asObjOrNull() ?: throw ApiException(0, "通知详情格式异常")
        val nested = (o["thread"] as? JsonObject) ?: o
        return Cached(Parsers.notificationThread(nested))
    }

    /** 单条标为已读：成功后才更新内存缓存；失败抛异常由 UI 回滚。 */
    suspend fun markNotificationRead(thread: NotificationThread) {
        api.patchNotificationRead(thread.id)
        locallyRead.add(thread.id)
        notifMem.keys.toList().forEach { k ->
            val (paged, ts, filter) = notifMem[k] ?: return@forEach
            val updated = paged.items.map { if (it.id == thread.id) it.copy(unread = false) else it }
            val filtered = if (filter == NotificationFilter.UNREAD) updated.filterNot { it.id == thread.id } else updated
            notifMem[k] = Triple(paged.copy(items = filtered), ts, filter)
        }
        if (thread.unread) countMem?.let { (c, t) -> countMem = c.copy(unread = (c.unread - 1).coerceAtLeast(0)) to t }
    }

    /** 全部/批量标为已读：ids 为空表示全部。 */
    suspend fun markAllNotificationsRead(threads: List<NotificationThread>) {
        api.putNotificationsRead(null)
        threads.forEach { locallyRead.add(it.id) }
        notifMem.keys.toList().forEach { k ->
            val (paged, ts, filter) = notifMem[k] ?: return@forEach
            val updated = paged.items.map { it.copy(unread = false) }
            notifMem[k] = Triple(paged.copy(items = if (filter == NotificationFilter.UNREAD) emptyList() else updated), ts, filter)
        }
        countMem?.let { (c, t) -> countMem = c.copy(unread = 0) to t }
    }

    fun rememberCount(unread: Int) {
        val now = System.currentTimeMillis()
        val base = countMem?.first ?: NotificationCount(unread, unread, 0)
        countMem = base.copy(unread = unread.coerceAtLeast(0)) to now
    }

    fun clearNotificationMemory() {
        notifMem.clear()
        locallyRead.clear()
        countMem = null
    }

    // ---------- 写操作（用户主动触发；白名单见 GiteeApi.isWriteAllowed） ----------
    suspend fun isStarred(owner: String, repo: String): Boolean = withContext(Dispatchers.IO) {
        api.getStatus("/user/starred/${enc(owner)}/${enc(repo)}") == 204
    }

    suspend fun setStarred(owner: String, repo: String, starred: Boolean) = withContext(Dispatchers.IO) {
        val path = "/user/starred/${enc(owner)}/${enc(repo)}"
        if (starred) api.writeForm("PUT", path) else api.writeForm("DELETE", path)
    }

    suspend fun isWatched(owner: String, repo: String): Boolean = withContext(Dispatchers.IO) {
        api.getStatus("/user/subscriptions/${enc(owner)}/${enc(repo)}") == 204
    }

    suspend fun setWatched(owner: String, repo: String, watched: Boolean) = withContext(Dispatchers.IO) {
        val path = "/user/subscriptions/${enc(owner)}/${enc(repo)}"
        if (watched) api.writeForm("PUT", path, mapOf("watch_type" to "watching"))
        else api.writeForm("DELETE", path)
    }

    suspend fun forkRepo(owner: String, repo: String): Repo? = withContext(Dispatchers.IO) {
        val el = api.writeForm("POST", "${repoPath(owner, repo)}/forks")
        el.asObjOrNull()?.let { runCatching { Parsers.repo(it) }.getOrNull() }
    }

    suspend fun isFollowing(username: String): Boolean = withContext(Dispatchers.IO) {
        api.getStatus("/user/following/${enc(username)}") == 204
    }

    suspend fun setFollowing(username: String, following: Boolean) = withContext(Dispatchers.IO) {
        val path = "/user/following/${enc(username)}"
        if (following) api.writeForm("PUT", path) else api.writeForm("DELETE", path)
    }

    suspend fun createIssue(owner: String, repo: String, title: String, body: String): Issue? = withContext(Dispatchers.IO) {
        val el = api.writeForm(
            "POST", "/repos/${enc(owner)}/issues",
            mapOf("repo" to repo, "title" to title.trim(), "body" to body),
        )
        el.asObjOrNull()?.let { runCatching { Parsers.issue(it) }.getOrNull() }
    }

    suspend fun updateIssueState(owner: String, repo: String, number: String, state: String) = withContext(Dispatchers.IO) {
        api.writeForm(
            "PATCH", "/repos/${enc(owner)}/issues/${enc(number)}",
            mapOf("repo" to repo, "state" to state),
        )
    }

    suspend fun addIssueComment(owner: String, repo: String, number: String, body: String): Comment? = withContext(Dispatchers.IO) {
        val el = api.writeForm(
            "POST", "${repoPath(owner, repo)}/issues/${enc(number)}/comments",
            mapOf("body" to body),
        )
        el.asObjOrNull()?.let { runCatching { Parsers.comment(it) }.getOrNull() }
    }

    suspend fun addPullComment(owner: String, repo: String, number: Int, body: String): Comment? = withContext(Dispatchers.IO) {
        val el = api.writeForm(
            "POST", "${repoPath(owner, repo)}/pulls/$number/comments",
            mapOf("body" to body),
        )
        el.asObjOrNull()?.let { runCatching { Parsers.comment(it) }.getOrNull() }
    }

    suspend fun updatePullState(owner: String, repo: String, number: Int, state: String) = withContext(Dispatchers.IO) {
        api.writeForm("PATCH", "${repoPath(owner, repo)}/pulls/$number", mapOf("state" to state))
    }

    suspend fun mergePull(owner: String, repo: String, number: Int, method: String = "merge") = withContext(Dispatchers.IO) {
        api.writeForm(
            "PUT", "${repoPath(owner, repo)}/pulls/$number/merge",
            mapOf("merge_method" to method),
        )
    }

    suspend fun reviewPull(owner: String, repo: String, number: Int, force: Boolean = false) = withContext(Dispatchers.IO) {
        api.writeForm("POST", "${repoPath(owner, repo)}/pulls/$number/review", mapOf("force" to force.toString()))
    }

    suspend fun testPull(owner: String, repo: String, number: Int, force: Boolean = false) = withContext(Dispatchers.IO) {
        api.writeForm("POST", "${repoPath(owner, repo)}/pulls/$number/test", mapOf("force" to force.toString()))
    }

    suspend fun createPull(
        owner: String, repo: String, title: String, head: String, base: String, body: String = "",
    ): Pull? = withContext(Dispatchers.IO) {
        val el = api.writeForm(
            "POST", "${repoPath(owner, repo)}/pulls",
            mapOf("title" to title.trim(), "head" to head.trim(), "base" to base.trim(), "body" to body),
        )
        el.asObjOrNull()?.let { runCatching { Parsers.pull(it) }.getOrNull() }
    }

    suspend fun setIssueLabels(owner: String, repo: String, number: String, labels: List<String>) = withContext(Dispatchers.IO) {
        api.writeJsonArray("PUT", "${repoPath(owner, repo)}/issues/${enc(number)}/labels", labels)
    }

    suspend fun setPullLabels(owner: String, repo: String, number: Int, labels: List<String>) = withContext(Dispatchers.IO) {
        api.writeJsonArray("PUT", "${repoPath(owner, repo)}/pulls/$number/labels", labels)
    }

    // ---------- 图片鉴权头 ----------
    fun authHeaderForImage(url: String): String? {
        return null
    }
}

/** 解码 Gitee base64 内容（兼容换行与 URL-safe）。 */
fun decodeBase64Bytes(content: String): ByteArray {
    val cleaned = content.filterNot { it == '\n' || it == '\r' || it == ' ' }
    return try {
        Base64.decode(cleaned, Base64.DEFAULT)
    } catch (_: Exception) {
        try { Base64.decode(cleaned, Base64.URL_SAFE) } catch (_: Exception) { ByteArray(0) }
    }
}

fun decodeBase64Content(content: String): String = String(decodeBase64Bytes(content), Charsets.UTF_8)

fun isProbablyBinary(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val sample = bytes.take(2048)
    if (sample.any { it == 0.toByte() }) return true
    var nonPrintable = 0
    for (b in sample) {
        val v = b.toInt() and 0xFF
        if (v < 7 || (v in 14..31 && v != 27)) nonPrintable++
    }
    return nonPrintable * 100 / sample.size > 10
}
