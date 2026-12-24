package com.dsh.giteelite

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.giteelite.core.auth.OAuthClient
import com.dsh.giteelite.core.auth.OAuthException
import com.dsh.giteelite.core.data.AppSettings
import com.dsh.giteelite.core.data.GiteeRepository
import com.dsh.giteelite.core.data.HistoryEntry
import com.dsh.giteelite.core.data.LocalStore
import com.dsh.giteelite.core.model.Parsers
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.User
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.notify.NotificationSyncScheduler
import com.dsh.giteelite.core.ui.ImageLoader
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.navigation.AppTab
import com.dsh.giteelite.navigation.DeepLink
import com.dsh.giteelite.navigation.DeepLinkParser
import com.dsh.giteelite.navigation.Screen
import com.dsh.giteelite.widget.GiteeWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.util.UUID

sealed interface SessionState {
    data object Checking : SessionState
    data class NeedLogin(val message: String? = null) : SessionState
    data class Ready(val user: User) : SessionState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val graph: AppGraph = (app as GiteeLiteApp).graph
    val repo: GiteeRepository = graph.repo
    val store: LocalStore = graph.store
    val tokenStore = graph.tokenStore

    private val _session = MutableStateFlow<SessionState>(SessionState.Checking)
    val session: StateFlow<SessionState> = _session.asStateFlow()

    val settings: StateFlow<AppSettings> = store.settings
    val account: StateFlow<User?> = store.account
    val accounts: StateFlow<List<User>> = store.accounts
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

    // 多账号 / OAuth / 深链 / 应用锁
    var addAccountMode by mutableStateOf(false)
        private set
    var locked by mutableStateOf(false)
        private set
    private var lastBackgroundAt by mutableLongStateOf(0L)
    private var pendingDeepLink: DeepLink? = null
    private var oauthState: String? = null

    val stacks: Map<AppTab, SnapshotStateList<Screen>> = AppTab.entries.associateWith { mutableStateListOf<Screen>() }

    init {
        graph.onUnauthorized = { handleUnauthorized() }
        if (store.settings.value.biometricLockEnabled) locked = true
        if (store.settings.value.systemNotificationsEnabled) {
            NotificationSyncScheduler.apply(app, true, store.settings.value.notificationSyncMinutes)
        }
        val saved = store.account.value
        val token = saved?.let { tokenStore.readToken(it.login) } ?: tokenStore.readToken()
        if (!token.isNullOrBlank()) {
            // 旧版单令牌迁移到按账号加密保存，随后清掉旧键，避免被其他账号回退读取
            if (saved != null) {
                tokenStore.saveToken(saved.login, token)
                tokenStore.clear()
            }
        }
        if (token.isNullOrBlank()) {
            _session.value = SessionState.NeedLogin()
        } else {
            graph.holder.token = token
            if (saved != null) {
                _session.value = SessionState.Ready(saved)
                viewModelScope.launch {
                    refreshUnreadInternal(force = false)
                    validateExistingSession()
                    applyPendingDeepLink()
                }
            } else {
                viewModelScope.launch {
                    try {
                        val u = repo.me(force = true).value
                        store.saveAccount(u)
                        tokenStore.saveToken(u.login, token)
                        _session.value = SessionState.Ready(u)
                        refreshUnreadInternal(force = false)
                        applyPendingDeepLink()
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
            store.saveAccount(fresh)
            if (_session.value is SessionState.Ready) _session.value = SessionState.Ready(fresh)
        } catch (_: ApiException) {
            // 401 由全局 onUnauthorized 处理；网络失败保留缓存登录态
        } catch (_: Exception) {
        }
    }

    private fun handleUnauthorized() {
        // 正在校验待登录令牌（首次登录或添加账号）时的 401，不应清除当前已登录账号
        if (graph.holder.pending != null) {
            graph.holder.pending = null
            return
        }
        val login = store.account.value?.login
        val hadToken = graph.holder.token != null
        val wasReady = _session.value is SessionState.Ready
        graph.holder.token = null
        graph.holder.pending = null
        if (login != null) {
            tokenStore.removeToken(login)
            store.removeAccount(login)
        } else {
            tokenStore.clearAllTokens()
            store.saveAccount(null)
        }
        repo.clearNotificationMemory()
        _unread.value = null
        store.setWidgetUnread(0)
        GiteeWidgetProvider.refresh(getApplication(), 0)
        if (hadToken || wasReady) {
            val fallback = store.account.value
            val fallbackToken = fallback?.let { tokenStore.readToken(it.login) }
            if (fallback != null && !fallbackToken.isNullOrBlank()) {
                graph.holder.token = fallbackToken
                _session.value = SessionState.Ready(fallback)
                viewModelScope.launch(Dispatchers.Main) {
                    stacks.values.forEach { it.clear() }
                    selectedTab = AppTab.HOME
                }
                refreshUnread(true)
                return
            }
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
        if (_session.value !is SessionState.Checking) syncSessionFromStore()
        val s = store.settings.value
        if (s.biometricLockEnabled && lastBackgroundAt > 0 && !addAccountMode) {
            val timeout = s.lockTimeoutSec
            val elapsed = System.currentTimeMillis() - lastBackgroundAt
            if (timeout == 0 || (timeout > 0 && elapsed >= timeout * 1000L)) {
                locked = true
            }
        }
        if (_session.value is SessionState.Ready) refreshUnread(false)
    }

    /** 独立详情 Activity 中切换/退出账号后，主 Activity 返回前台时同步会话。 */
    private fun syncSessionFromStore() {
        val acc = store.account.value
        val sess = _session.value
        if (acc == null) {
            if (sess is SessionState.Ready) {
                graph.holder.token = null
                _unread.value = null
                stacks.values.forEach { it.clear() }
                selectedTab = AppTab.HOME
                _session.value = SessionState.NeedLogin(null)
            }
            return
        }
        val token = tokenStore.readToken(acc.login)
        if (token.isNullOrBlank()) {
            if (sess is SessionState.Ready) {
                graph.holder.token = null
                _unread.value = null
                _session.value = SessionState.NeedLogin("登录已失效，请重新登录")
                refreshWidget(0)
            }
            return
        }
        if (sess !is SessionState.Ready || sess.user.login != acc.login) {
            if (sess is SessionState.NeedLogin && addAccountMode) return
            graph.holder.token = token
            repo.clearNotificationMemory()
            stacks.values.forEach { it.clear() }
            selectedTab = AppTab.HOME
            _session.value = SessionState.Ready(acc)
            refreshUnread(false)
        }
    }

    fun onBackground() {
        if (_session.value is SessionState.Ready) lastBackgroundAt = System.currentTimeMillis()
    }

    fun unlock() {
        locked = false
        lastBackgroundAt = 0L
    }

    fun lockNow() {
        if (store.settings.value.biometricLockEnabled) locked = true
    }

    fun refreshUnread(force: Boolean = false) {
        if (_session.value !is SessionState.Ready) return
        viewModelScope.launch { refreshUnreadInternal(force) }
    }

    private suspend fun refreshUnreadInternal(force: Boolean) {
        try {
            val count = repo.notificationCount(force).value
            _unread.value = count.unread
            store.setWidgetUnread(count.unread)
            store.setLastNotifiedUnread(count.unread)
            GiteeWidgetProvider.refresh(getApplication(), count.unread)
        } catch (e: ApiException) {
            if (e.statusCode == 401) return
            if (_unread.value == null) _unread.value = 0
        } catch (_: Exception) {
            if (_unread.value == null) _unread.value = 0
        }
    }

    fun setUnreadLocally(count: Int?) {
        val v = count?.coerceAtLeast(0)
        _unread.value = v
        v?.let {
            store.setWidgetUnread(it)
            store.setLastNotifiedUnread(it)
            GiteeWidgetProvider.refresh(getApplication(), it)
        }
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
            completeLogin(user, token)
        } catch (e: ApiException) {
            graph.holder.pending = null
            e.userMessage
        } catch (e: Exception) {
            graph.holder.pending = null
            "登录失败：${e.message ?: "未知错误"}"
        }
    }

    private suspend fun completeLogin(user: User, token: String): String? {
        tokenStore.saveToken(user.login, token)
        tokenStore.clear() // 清掉旧版单令牌键
        graph.holder.token = token
        graph.holder.pending = null
        store.saveAccount(user)
        repo.clearNotificationMemory()
        addAccountMode = false
        _session.value = SessionState.Ready(user)
        refreshUnread(true)
        if (store.settings.value.systemNotificationsEnabled) {
            NotificationSyncScheduler.syncNow(getApplication())
        }
        applyPendingDeepLink()
        return null
    }

    suspend fun revalidateToken(): String? {
        return try {
            val u = repo.me(force = true).value
            store.saveAccount(u)
            if (_session.value is SessionState.Ready) _session.value = SessionState.Ready(u)
            null
        } catch (e: ApiException) {
            e.userMessage
        } catch (e: Exception) {
            "校验失败：${e.message ?: "未知错误"}"
        }
    }

    fun logout(clearCache: Boolean, clearHistory: Boolean) {
        logoutCurrentAccount(clearCache, clearHistory)
    }

    /** 退出当前账号；若还有其他已保存账号则自动切换到下一个。 */
    fun logoutCurrentAccount(clearCache: Boolean, clearHistory: Boolean) {
        val current = store.account.value
        graph.holder.token = null
        graph.holder.pending = null
        if (current != null) {
            tokenStore.removeToken(current.login)
            store.removeAccount(current.login)
        } else {
            tokenStore.clearAllTokens()
            store.saveAccount(null)
        }
        repo.clearNotificationMemory()
        _unread.value = null
        store.setWidgetUnread(0)
        refreshWidget(0)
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
        val fallback = store.account.value
        val token = fallback?.let { tokenStore.readToken(it.login) }
        if (fallback != null && !token.isNullOrBlank()) {
            graph.holder.token = token
            _session.value = SessionState.Ready(fallback)
            refreshUnread(true)
        } else {
            _session.value = SessionState.NeedLogin(null)
        }
    }

    fun switchAccount(login: String): String? {
        val user = store.findAccount(login) ?: return "账号不存在"
        val token = tokenStore.readToken(login) ?: return "该账号的令牌已失效，请重新登录"
        graph.holder.token = token
        store.switchAccount(login)
        repo.clearNotificationMemory()
        stacks.values.forEach { it.clear() }
        selectedTab = AppTab.HOME
        _session.value = SessionState.Ready(user)
        viewModelScope.launch {
            refreshUnread(true)
            validateExistingSession()
        }
        return null
    }

    fun removeAccount(login: String): String? {
        val active = store.account.value?.login
        tokenStore.removeToken(login)
        store.removeAccount(login)
        repo.clearNotificationMemory()
        if (active.equals(login, true)) {
            stacks.values.forEach { it.clear() }
            selectedTab = AppTab.HOME
            val fallback = store.account.value
            val token = fallback?.let { tokenStore.readToken(it.login) }
            if (fallback != null && !token.isNullOrBlank()) {
                graph.holder.token = token
                _unread.value = null
                _session.value = SessionState.Ready(fallback)
                refreshUnread(true)
            } else {
                graph.holder.token = null
                _unread.value = null
                _session.value = SessionState.NeedLogin(null)
            }
        }
        return null
    }

    fun startAddAccount() {
        if (_session.value !is SessionState.Ready) return
        addAccountMode = true
        _session.value = SessionState.NeedLogin(null)
    }

    fun cancelAddAccount() {
        addAccountMode = false
        val current = store.account.value
        val token = current?.let { tokenStore.readToken(it.login) }
        if (current != null && !token.isNullOrBlank()) {
            graph.holder.token = token
            _session.value = SessionState.Ready(current)
        } else {
            _session.value = SessionState.NeedLogin(null)
        }
    }

    // ---------- OAuth ----------
    fun saveOAuthConfig(clientId: String, clientSecret: String) {
        store.setOAuthClientId(clientId)
        if (clientSecret.isNotBlank()) tokenStore.saveSecret(OAUTH_SECRET_KEY, clientSecret.trim())
    }

    fun oauthSecret(): String = tokenStore.readSecret(OAUTH_SECRET_KEY).orEmpty()

    fun buildOAuthUrl(): String? {
        val clientId = store.settings.value.oauthClientId.trim()
        if (clientId.isBlank()) return null
        val state = UUID.randomUUID().toString().replace("-", "")
        oauthState = state
        return OAuthClient.buildAuthorizeUrl(clientId, state)
    }

    suspend fun handleOAuthRedirect(uri: String): String? {
        val redirect = OAuthClient.parseRedirect(uri) ?: return "OAuth 回调地址无效"
        if (!redirect.error.isNullOrBlank()) {
            return "OAuth 授权失败：${redirect.errorDescription ?: redirect.error}"
        }
        val expected = oauthState
        if (expected.isNullOrBlank() || redirect.state != expected) {
            return "OAuth state 校验失败，请重新发起登录"
        }
        if (redirect.code.isNullOrBlank()) return "OAuth 回调缺少授权码"
        val clientId = store.settings.value.oauthClientId.trim()
        val secret = oauthSecret()
        if (clientId.isBlank() || secret.isBlank()) return "请先填写 OAuth Client ID 与 Client Secret"
        return try {
            val token = OAuthClient.exchangeToken(redirect.code, clientId, secret)
            graph.holder.pending = token
            val el = graph.api.getJson("/user")
            val obj = el as? JsonObject ?: throw ApiException(0, "登录响应格式异常")
            val user = Parsers.user(obj)
            if (user.login.isBlank()) throw ApiException(0, "登录响应缺少用户信息")
            oauthState = null
            completeLogin(user, token)
        } catch (e: OAuthException) {
            graph.holder.pending = null
            e.userMessage
        } catch (e: ApiException) {
            graph.holder.pending = null
            e.userMessage
        } catch (e: Exception) {
            graph.holder.pending = null
            "OAuth 登录失败：${e.message ?: "未知错误"}"
        }
    }

    // ---------- 深链 / 分享 ----------
    fun handleDeepLinkUri(uri: String): Boolean {
        val link = DeepLinkParser.parse(uri) ?: return false
        handleDeepLink(link)
        return true
    }

    fun handleSharedText(text: String): Boolean {
        val link = DeepLinkParser.extractFromSharedText(text) ?: return false
        handleDeepLink(link)
        return true
    }

    fun handleDeepLink(link: DeepLink) {
        if (link is DeepLink.OAuthCallback) return
        if (_session.value !is SessionState.Ready) {
            pendingDeepLink = link
            return
        }
        navigateDeepLink(link)
    }

    private fun applyPendingDeepLink() {
        val link = pendingDeepLink ?: return
        pendingDeepLink = null
        if (_session.value is SessionState.Ready) navigateDeepLink(link)
    }

    private fun navigateDeepLink(link: DeepLink) {
        when (link) {
            is DeepLink.Repo -> navigateExternal(Screen.RepoDetail(link.owner, link.repo), AppTab.HOME)
            is DeepLink.User -> navigateExternal(Screen.UserProfile(link.login), AppTab.HOME)
            is DeepLink.Issue -> navigateExternal(Screen.IssueDetail(link.owner, link.repo, link.number), AppTab.HOME)
            is DeepLink.Pull -> navigateExternal(Screen.PullDetail(link.owner, link.repo, link.number), AppTab.HOME)
            is DeepLink.Commit -> navigateExternal(Screen.CommitDetail(link.owner, link.repo, link.sha), AppTab.HOME)
            is DeepLink.File -> navigateExternal(Screen.FileViewer(link.owner, link.repo, link.path, link.ref), AppTab.HOME)
            is DeepLink.Search -> openSearch(link.query)
            is DeepLink.Notifications -> {
                stacks[AppTab.HOME]?.clear()
                selectedTab = AppTab.HOME
                stacks[AppTab.HOME]?.add(Screen.Notifications())
            }
            is DeepLink.Local -> when (link.page) {
                "bookmarks" -> navigateExternal(Screen.Bookmarks, AppTab.ME)
                "history" -> navigateExternal(Screen.History, AppTab.ME)
                "myrepos" -> navigateExternal(Screen.MyRepos(), AppTab.ME)
                "settings" -> navigateExternal(Screen.Settings, AppTab.ME)
                "me" -> {
                    stacks[AppTab.ME]?.clear()
                    selectedTab = AppTab.ME
                }
            }
            is DeepLink.OAuthCallback -> Unit
        }
    }

    private fun navigateExternal(screen: Screen, tab: AppTab) {
        stacks[tab]?.clear()
        selectedTab = tab
        stacks[tab]?.add(screen)
    }

    fun openFromWidget(action: String?) {
        when (action) {
            GiteeWidgetProvider.ACTION_SEARCH -> openSearch(null)
            GiteeWidgetProvider.ACTION_NOTIFICATIONS -> {
                stacks[AppTab.HOME]?.clear()
                selectedTab = AppTab.HOME
                stacks[AppTab.HOME]?.add(Screen.Notifications())
            }
            GiteeWidgetProvider.ACTION_BOOKMARKS -> navigateExternal(Screen.Bookmarks, AppTab.ME)
        }
    }

    fun openNotifications() {
        navigateExternal(Screen.Notifications(), AppTab.HOME)
    }

    /** 供一镜到底独立详情 Activity 初始化任意目标页面导航栈。 */
    fun openScreenAsRoot(screen: Screen) {
        stacks[AppTab.HOME]?.clear()
        selectedTab = AppTab.HOME
        stacks[AppTab.HOME]?.add(screen)
    }

    fun openRepoAsRoot(owner: String, repo: String) = openScreenAsRoot(Screen.RepoDetail(owner, repo))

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

    fun currentToken(): String? = tokenStore.readToken(store.account.value?.login)

    private fun refreshWidget(unread: Int) = GiteeWidgetProvider.refresh(getApplication(), unread)

    private companion object {
        const val OAUTH_SECRET_KEY = "oauth_client_secret"
    }
}
