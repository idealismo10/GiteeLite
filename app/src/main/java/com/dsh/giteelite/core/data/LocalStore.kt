package com.dsh.giteelite.core.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.dsh.giteelite.core.model.AppJson
import com.dsh.giteelite.core.model.Parsers
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

enum class ThemeMode(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val codeFontSizeSp: Int = 13,
    val hapticsEnabled: Boolean = true,
)

data class HistoryEntry(val repo: Repo, val visitedAt: Long)

data class CachedEntry(val raw: String, val savedAt: Long)

class LocalStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("giteelite_prefs", Context.MODE_PRIVATE)
    private val cacheDir = File(appContext.cacheDir, "api_cache").apply { mkdirs() }
    val imageCacheDir: File = File(appContext.cacheDir, "image_cache").apply { mkdirs() }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _account = MutableStateFlow(loadAccount())
    val account: StateFlow<User?> = _account.asStateFlow()

    private val _bookmarks = MutableStateFlow(loadBookmarks())
    val bookmarks: StateFlow<List<Repo>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private val _searchHistory = MutableStateFlow(loadSearchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    // ---------- 设置 ----------
    private fun loadSettings(): AppSettings {
        val theme = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
        return AppSettings(
            themeMode = theme,
            dynamicColor = prefs.getBoolean("dynamic_color", true),
            codeFontSizeSp = prefs.getInt("code_font_size", 13).coerceIn(10, 22),
            hapticsEnabled = prefs.getBoolean("haptics_enabled", true),
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    fun setCodeFontSize(sp: Int) {
        val v = sp.coerceIn(10, 22)
        prefs.edit().putInt("code_font_size", v).apply()
        _settings.value = _settings.value.copy(codeFontSizeSp = v)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("haptics_enabled", enabled).apply()
        _settings.value = _settings.value.copy(hapticsEnabled = enabled)
    }

    // ---------- 账号摘要（非敏感） ----------
    private fun loadAccount(): User? {
        val raw = prefs.getString("account_json", null) ?: return null
        return try { Parsers.user(AppJson.parseToJsonElement(raw) as JsonObject) } catch (_: Exception) { null }
    }

    fun saveAccount(user: User?) {
        if (user == null) prefs.edit().remove("account_json").apply()
        else prefs.edit().putString("account_json", userToJson(user).toString()).apply()
        _account.value = user
    }

    // ---------- 本地收藏 ----------
    private fun loadBookmarks(): List<Repo> {
        return try {
            val arr = AppJson.parseToJsonElement(prefs.getString("bookmarks_json", "[]") ?: "[]") as? JsonArray ?: return emptyList()
            arr.mapNotNull { (it as? JsonObject)?.let { o -> runCatching { Parsers.repo(o) }.getOrNull() } }
        } catch (_: Exception) { emptyList() }
    }

    fun toggleBookmark(repo: Repo): Boolean {
        val current = _bookmarks.value
        val exists = current.any { it.fullName.equals(repo.fullName, true) }
        val next = if (exists) current.filterNot { it.fullName.equals(repo.fullName, true) } else listOf(repo) + current
        prefs.edit().putString("bookmarks_json", JsonArray(next.map { repoToJson(it) }).toString()).apply()
        _bookmarks.value = next
        return !exists
    }

    fun isBookmarked(fullName: String): Boolean = _bookmarks.value.any { it.fullName.equals(fullName, true) }

    // ---------- 浏览历史 ----------
    private fun loadHistory(): List<HistoryEntry> {
        return try {
            val arr = AppJson.parseToJsonElement(prefs.getString("history_json", "[]") ?: "[]") as? JsonArray ?: return emptyList()
            arr.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val r = (o["repo"] as? JsonObject)?.let { runCatching { Parsers.repo(it) }.getOrNull() } ?: return@mapNotNull null
                HistoryEntry(r, (o["visited_at"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L)
            }
        } catch (_: Exception) { emptyList() }
    }

    fun recordVisit(repo: Repo) {
        val now = System.currentTimeMillis()
        val next = (listOf(HistoryEntry(repo, now)) + _history.value.filterNot { it.repo.fullName.equals(repo.fullName, true) }).take(100)
        persistHistory(next)
    }

    private fun persistHistory(list: List<HistoryEntry>) {
        val arr = buildJsonArray {
            list.forEach { e ->
                add(buildJsonObject {
                    put("repo", repoToJson(e.repo))
                    put("visited_at", e.visitedAt)
                })
            }
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
        _history.value = list
    }

    fun clearHistory() {
        prefs.edit().remove("history_json").apply()
        _history.value = emptyList()
    }

    // ---------- 搜索历史 ----------
    private fun loadSearchHistory(): List<String> {
        return try {
            val arr = AppJson.parseToJsonElement(prefs.getString("search_history_json", "[]") ?: "[]") as? JsonArray ?: return emptyList()
            arr.mapNotNull { (it as? JsonPrimitive)?.content }.filter { it.isNotBlank() }
        } catch (_: Exception) { emptyList() }
    }

    fun addSearchHistory(q: String) {
        val term = q.trim()
        if (term.isBlank()) return
        val next = (listOf(term) + _searchHistory.value.filterNot { it.equals(term, true) }).take(20)
        prefs.edit().putString("search_history_json", JsonArray(next.map { JsonPrimitive(it) }).toString()).apply()
        _searchHistory.value = next
    }

    fun removeSearchHistory(q: String) {
        val next = _searchHistory.value.filterNot { it == q }
        prefs.edit().putString("search_history_json", JsonArray(next.map { JsonPrimitive(it) }).toString()).apply()
        _searchHistory.value = next
    }

    fun clearSearchHistory() {
        prefs.edit().remove("search_history_json").apply()
        _searchHistory.value = emptyList()
    }

    // ---------- 缓存（结构化 API 响应，LRU 50MB） ----------
    private val accessCounter = AtomicLong(0)

    private fun cacheFile(key: String): File {
        val safe = key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100) + "_" + Integer.toHexString(key.hashCode())
        return File(cacheDir, safe)
    }

    @Synchronized
    fun cacheGet(key: String): CachedEntry? {
        val f = cacheFile(key)
        if (!f.isFile) return null
        return try {
            val text = f.readText()
            val nl = text.indexOf('\n')
            if (nl <= 0) return null
            val ts = text.substring(0, nl).toLongOrNull() ?: return null
            accessCounter.incrementAndGet()
            f.setLastModified(System.currentTimeMillis())
            CachedEntry(text.substring(nl + 1), ts)
        } catch (_: Exception) { null }
    }

    @Synchronized
    fun cachePut(key: String, raw: String) {
        try {
            val f = cacheFile(key)
            val tmp = File(cacheDir, f.name + ".tmp")
            tmp.writeText("${System.currentTimeMillis()}\n$raw")
            if (!tmp.renameTo(f)) {
                f.writeText(tmp.readText())
                tmp.delete()
            }
            trimCache()
        } catch (_: Exception) {
            // 缓存写失败不影响主流程
        }
    }

    private fun trimCache() {
        val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(".tmp").not() } ?: return
        var total = files.sumOf { it.length() }
        val limit = 50L * 1024 * 1024
        if (total <= limit) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (total <= limit * 8 / 10) break
            total -= f.length()
            f.delete()
        }
    }

    fun cacheSizeBytes(): Long {
        fun dirSize(d: File): Long = d.listFiles()?.sumOf { if (it.isDirectory) dirSize(it) else it.length() } ?: 0L
        return dirSize(cacheDir) + dirSize(imageCacheDir)
    }

    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
        imageCacheDir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        fun isNetworkAvailable(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
}

fun userToJson(u: User): JsonObject = buildJsonObject {
    put("id", u.id)
    put("login", u.login)
    put("name", u.name)
    put("avatar_url", u.avatarUrl)
    put("email", u.email)
    put("bio", u.bio)
    put("html_url", u.htmlUrl)
    put("followers", u.followers)
    put("following", u.following)
    put("public_repos", u.publicRepos)
    put("company", u.company)
    put("location", u.location)
    put("blog", u.blog)
}

fun repoToJson(r: Repo): JsonObject = buildJsonObject {
    put("id", r.id)
    put("full_name", r.fullName)
    put("name", r.name)
    put("path", r.name)
    put("description", r.description)
    put("html_url", r.webUrl)
    put("default_branch", r.defaultBranch)
    put("private", r.isPrivate)
    put("fork", r.fork)
    put("stargazers_count", r.stars)
    put("forks_count", r.forks)
    put("watchers_count", r.watchers)
    put("open_issues_count", r.openIssues)
    put("language", r.language)
    put("pushed_at", r.pushedAt)
    put("updated_at", r.updatedAt)
    put("created_at", r.createdAt)
    put("license", r.license)
    put("homepage", r.homepage)
    put("ssh_url", r.sshUrl)
    put("clone_url", r.cloneUrl)
    putJsonObject("namespace") {
        put("path", r.owner)
        put("name", r.ownerName)
    }
    putJsonObject("owner") {
        put("login", r.owner)
        put("name", r.ownerName)
        put("avatar_url", r.ownerAvatar)
    }
    put("topics", JsonArray(r.topics.map { JsonPrimitive(it) }))
}
