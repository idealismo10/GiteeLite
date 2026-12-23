package com.dsh.giteeview

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.giteeview.core.data.AppSettings
import com.dsh.giteeview.core.data.GiteeRepository
import com.dsh.giteeview.core.data.HistoryEntry
import com.dsh.giteeview.core.data.LocalStore
import com.dsh.giteeview.core.model.Parsers
import com.dsh.giteeview.core.model.Repo
import com.dsh.giteeview.core.model.User
import com.dsh.giteeview.core.network.ApiException
import com.dsh.giteeview.core.ui.ImageLoader
import com.dsh.giteeview.core.ui.openInBrowser
import com.dsh.giteeview.navigation.AppTab
import com.dsh.giteeview.navigation.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

sealed interface SessionState {
    data object Checking : SessionState
    data class NeedLogin(val message: String? = null) : SessionState
    data class Ready(val user: User) : SessionState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val graph: AppGraph = (app as GiteeViewApp).graph
    val repo: GiteeRepository = graph.repo
    val store: LocalStore = graph.store

    private val _session = MutableStateFlow<SessionState>(SessionState.Checking)
    val session: StateFlow<SessionState> = _session.asStateFlow()

    val settings: StateFlow<AppSettings> = store.settings
    val account: StateFlow<User?> = store.account
    val bookmarks: StateFlow<List<Repo>> = store.bookmarks
    val history: StateFlow<List<HistoryEntry>> = store.history
    val searchHistory: StateFlow<List<String>> = store.searchHistory

    private val _unread = MutableStateFlow<Int?>(null)
    val unread: StateFlow<Int?> = _unread.asStateFlow()

    var selectedTab by mutableStateOf(AppTab.HOME)
        private set
    var searchFocusTick by mutableIntStateOf(0)
        private set
    var pendingSearchQuery by mutableStateOf<String?>(null)
        private set

    val stacks: Map<AppTab, SnapshotStateList<Screen>> = AppTab.entries.associateWith { mutableStateListOf<Screen>() }

    init {
        graph.onUnauthorized = { handleUnauthorized() }
        val token = graph.tokenStore.readToken()
        if (token.isNullOrBlank()) {
            _session.value = SessionState.NeedLogin()
        } else {
            graph.holder.token = token
            val saved = graph.store.account.value
            if (saved != null) {
                _session.value = SessionState.Ready(saved)
                viewModelScope.launch {
                    refreshUnreadInternal(force = false)
                    validateExistingSession()
                }
            } else {
                viewModelScope.launch {
                    try {
                        val u = repo.me(force = true).value
                        graph.store.saveAccount(u)
                        _session.value = SessionState.Ready(u)
                        refreshUnreadInternal(force = false)
                    } catch (e: ApiException) {
                        if (e.isUnauthorized) handleUnauthorized()
                        else _session.value = SessionState.NeedLogin("无法验证已保存的令牌：${e.userMessage}")
                    } catch (_: Exception) {
                        _session.value = SessionState.NeedLogin("无法验证已保存的令牌，请检查网络")
                    }
                }
            }
        }
    }

    private suspend fun validateExistingSession() {
        try {
            val fresh = repo.me(force = true).value
            graph.store.saveAccount(fresh)
            if (_session.value is SessionState.Ready) _session.value = SessionState.Ready(fresh)
        } catch (_: ApiException) {
            // 401 由全局 onUnauthorized 处理；网络失败保留缓存登录态
        } catch (_: Exception) {
        }
    }

    private fun handleUnauthorized() {
        val hadToken = graph.holder.token != null
        val wasReady = _session.value is SessionState.Ready
        graph.holder.token = null
        graph.holder.pending = null
        graph.tokenStore.clear()
        graph.store.saveAccount(null)
        repo.clearNotificationMemory()
        _unread.value = null
        if (hadToken || wasReady) {
            viewModelScope.launch(Dispatchers.Main) {
                stacks.values.forEach { it.clear() }
                selectedTab = AppTab.HOME
                if (_session.value !is SessionState.NeedLogin) {
                    _session.value = SessionState.NeedLogin("登录已失效，请重新登录")
                }
            }
        }
    }

    fun onForeground() {
        if (_session.value is SessionState.Ready) refreshUnread(false)
    }

    fun refreshUnread(force: Boolean = false) {
        if (_session.value !is SessionState.Ready) return
        viewModelScope.launch { refreshUnreadInternal(force) }
    }

    private suspend fun refreshUnreadInternal(force: Boolean) {
        try {
            val count = repo.notificationCount(force).value
            _unread.value = count.unread
        } catch (e: ApiException) {
            if (e.statusCode == 401) return
            if (_unread.value == null) _unread.value = 0
        } catch (_: Exception) {
            if (_unread.value == null) _unread.value = 0
        }
    }

    fun setUnreadLocally(count: Int?) {
        _unread.value = count?.coerceAtLeast(0)
    }

    suspend fun login(rawToken: String): String? {
        val token = rawToken.trim()
        if (token.isBlank()) return "请输入私人令牌"
        graph.holder.pending = token
        return try {
            val el = graph.api.getJson("/user")
            val obj = el as? JsonObject ?: throw ApiException(0, "登录响应格式异常")
            val user = Parsers.user(obj)
            if (user.login.isBlank()) throw ApiException(0, "登录响应缺少用户信息")
            graph.tokenStore.saveToken(token)
            graph.holder.token = token
            graph.holder.pending = null
            graph.store.saveAccount(user)
            repo.clearNotificationMemory()
            _session.value = SessionState.Ready(user)
            refreshUnread(true)
            null
        } catch (e: ApiException) {
            graph.holder.pending = null
            e.userMessage
        } catch (e: Exception) {
            graph.holder.pending = null
            "登录失败：${e.message ?: "未知错误"}"
        }
    }

    suspend fun revalidateToken(): String? {
        return try {
            val u = repo.me(force = true).value
            graph.store.saveAccount(u)
            if (_session.value is SessionState.Ready) _session.value = SessionState.Ready(u)
            null
        } catch (e: ApiException) {
            e.userMessage
        } catch (e: Exception) {
            "校验失败：${e.message ?: "未知错误"}"
        }
    }

    fun logout(clearCache: Boolean, clearHistory: Boolean) {
        graph.holder.token = null
        graph.holder.pending = null
        graph.tokenStore.clear()
        graph.store.saveAccount(null)
        repo.clearNotificationMemory()
        _unread.value = null
        if (clearHistory) {
            graph.store.clearHistory()
            graph.store.clearSearchHistory()
        }
        if (clearCache) {
            graph.store.clearCache()
            ImageLoader.clearMemory()
        }
        stacks.values.forEach { it.clear() }
        selectedTab = AppTab.HOME
        _session.value = SessionState.NeedLogin(null)
    }

    // ---------- 导航 ----------
    fun navigate(screen: Screen) {
        stacks[selectedTab]?.add(screen)
    }

    fun back(): Boolean {
        val stack = stacks[selectedTab] ?: return false
        return stack.removeLastOrNull() != null
    }

    fun popToRoot(tab: AppTab = selectedTab) {
        stacks[tab]?.clear()
    }

    fun selectTab(tab: AppTab) {
        val stack = stacks[tab]
        if (selectedTab == tab && stack != null && stack.isNotEmpty()) {
            stack.clear()
            return
        }
        selectedTab = tab
        if (tab == AppTab.HOME) refreshUnread(false)
    }

    fun openSearchFromHome() = openSearch(null)

    fun openSearch(query: String?) {
        stacks[AppTab.SEARCH]?.clear()
        selectedTab = AppTab.SEARCH
        pendingSearchQuery = query
        searchFocusTick++
    }

    fun consumePendingSearchQuery(): String? {
        val q = pendingSearchQuery
        pendingSearchQuery = null
        return q
    }

    fun openBrowser(url: String) {
        getApplication<Application>().openInBrowser(url)
    }

    fun recordVisit(repo: Repo) {
        store.recordVisit(repo)
    }
}

