package com.dsh.giteelite.core.model

data class User(
    val id: Long = 0,
    val login: String,
    val name: String = "",
    val avatarUrl: String = "",
    val email: String? = null,
    val bio: String = "",
    val htmlUrl: String = "",
    val followers: Int = 0,
    val following: Int = 0,
    val publicRepos: Int = 0,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null,
) {
    val displayName: String get() = name.ifBlank { login }
}

data class Repo(
    val id: Long = 0,
    val fullName: String,
    val owner: String,
    val ownerName: String = "",
    val ownerAvatar: String = "",
    val name: String,
    val description: String = "",
    val htmlUrl: String = "",
    val defaultBranch: String = "master",
    val isPrivate: Boolean = false,
    val fork: Boolean = false,
    val stars: Int = 0,
    val forks: Int = 0,
    val watchers: Int = 0,
    val openIssues: Int = 0,
    val language: String? = null,
    val pushedAt: String? = null,
    val updatedAt: String? = null,
    val createdAt: String? = null,
    val license: String? = null,
    val homepage: String? = null,
    val sshUrl: String = "",
    val cloneUrl: String = "",
    val topics: List<String> = emptyList(),
) {
    val webUrl: String get() = htmlUrl.ifBlank { "https://gitee.com/$fullName" }
    val shortOwnerName: String get() = ownerName.ifBlank { owner }
}

data class ContentItem(
    val name: String,
    val path: String,
    val type: String, // dir / file / symlink / submodule
    val size: Long? = null,
    val sha: String = "",
    val htmlUrl: String = "",
    val downloadUrl: String = "",
    val isBinary: Boolean = false,
)

data class FileContent(
    val name: String,
    val path: String,
    val size: Long = 0,
    val encoding: String = "",
    val content: String = "", // base64
    val htmlUrl: String = "",
    val downloadUrl: String = "",
    val sha: String = "",
)

data class CommitFile(
    val filename: String,
    val previousFilename: String? = null,
    val status: String = "",
    val additions: Int = 0,
    val deletions: Int = 0,
    val changes: Int = 0,
    val patch: String? = null,
    val blobUrl: String = "",
    val rawUrl: String = "",
)

data class Commit(
    val sha: String,
    val message: String,
    val authorName: String = "",
    val authorEmail: String = "",
    val authoredAt: String? = null,
    val authorLogin: String? = null,
    val authorAvatar: String = "",
    val committerName: String = "",
    val committedAt: String? = null,
    val htmlUrl: String = "",
    val parentShas: List<String> = emptyList(),
    val files: List<CommitFile> = emptyList(),
    val additions: Int = 0,
    val deletions: Int = 0,
    val truncated: Boolean = false,
) {
    val shortSha: String get() = sha.take(7)
    val title: String get() = message.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "(无提交信息)" }
}

data class Label(val name: String, val color: String = "")

data class Issue(
    val number: String,
    val title: String,
    val state: String = "open",
    val body: String = "",
    val userLogin: String = "",
    val userAvatar: String = "",
    val labels: List<Label> = emptyList(),
    val comments: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val htmlUrl: String = "",
    val isPullRequest: Boolean = false,
    val type: String? = null,
    val repoFullName: String = "",
) {
    val isOpen: Boolean get() = state.equals("open", true) || state.equals("progressing", true) || state.equals("reopened", true)
}

data class Comment(
    val id: String,
    val body: String,
    val userLogin: String = "",
    val userAvatar: String = "",
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val htmlUrl: String = "",
)

data class Pull(
    val number: Int,
    val title: String,
    val state: String = "open",
    val mergedAt: String? = null,
    val body: String = "",
    val userLogin: String = "",
    val userAvatar: String = "",
    val labels: List<Label> = emptyList(),
    val comments: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val closedAt: String? = null,
    val htmlUrl: String = "",
    val headRef: String = "",
    val headSha: String = "",
    val baseRef: String = "",
    val baseSha: String = "",
    val draft: Boolean = false,
    val mergeable: Boolean? = null,
    val additions: Int? = null,
    val deletions: Int? = null,
    val changedFiles: Int? = null,
    val repoFullName: String = "",
) {
    // Gitee 的 PR 可能“关闭后重新打开”：state=open 但 closed_at 仍有历史值，必须以 state 为准。
    val isMerged: Boolean get() = state.equals("merged", true) || !mergedAt.isNullOrBlank()
    val isClosed: Boolean get() = !isMerged && (state.equals("closed", true) || (state.isBlank() && closedAt != null))
    val isOpen: Boolean get() = !isMerged && !isClosed
    val statusKey: String get() = when { isMerged -> "merged"; isClosed -> "closed"; else -> "open" }
}

data class NotificationThread(
    val id: String,
    val repoFullName: String = "",
    val repoHtmlUrl: String = "",
    val subjectTitle: String = "",
    val subjectType: String = "",
    val subjectUrl: String = "",
    val unread: Boolean = false,
    val reason: String = "",
    val updatedAt: String? = null,
    val createdAt: String? = null,
    val lastReadAt: String? = null,
    val htmlUrl: String = "",
    val actorLogin: String = "",
    val actorAvatar: String = "",
) {
    val typeLabel: String
        get() = when (subjectType.lowercase()) {
            "issue" -> "Issue"
            "pullrequest", "pull_request", "pull" -> "Pull Request"
            "commit" -> "提交"
            "release" -> "发布"
            "branch" -> "分支"
            "tag" -> "标签"
            else -> subjectType.ifBlank { "通知" }
        }
}

data class NotificationCount(val unread: Int, val total: Int, val messages: Int)

data class Release(
    val id: Long = 0,
    val tagName: String,
    val name: String = "",
    val body: String = "",
    val htmlUrl: String = "",
    val createdAt: String? = null,
    val publishedAt: String? = null,
    val prerelease: Boolean = false,
    val authorLogin: String = "",
    val assets: List<ReleaseAsset> = emptyList(),
) {
    val displayName: String get() = name.ifBlank { tagName }
}

data class ReleaseAsset(val name: String, val downloadUrl: String = "", val size: Long = 0)

/** Gitee 发布列表默认按时间从旧到新返回；统一按发布时间（缺失时用创建时间）从新到旧排序。 */
fun sortReleasesNewestFirst(list: List<Release>): List<Release> =
    list.sortedWith(
        compareByDescending<Release> { parseTimeOrNull(it.publishedAt ?: it.createdAt)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE }
            .thenByDescending { it.id }
            .thenByDescending { it.tagName },
    )

data class Contributor(val name: String, val email: String = "", val contributions: Int = 0, val avatarUrl: String = "", val htmlUrl: String = "")

data class LanguageStat(val language: String, val color: String, val percent: Float, val bytes: Long)

data class Branch(val name: String, val sha: String = "") {
    val isTag: Boolean get() = false
}

data class Tag(val name: String, val sha: String = "", val date: String? = null)

data class SearchResult(
    val repos: List<Repo> = emptyList(),
    val users: List<User> = emptyList(),
    val issues: List<Issue> = emptyList(),
    val totalCount: Int? = null,
    val hasMore: Boolean = false,
)

data class Paged<T>(val items: List<T>, val page: Int, val hasMore: Boolean)
