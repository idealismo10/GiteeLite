package com.dsh.giteelite.feature.search

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.GiteeLiteApp
import com.dsh.giteelite.core.data.Cached
import com.dsh.giteelite.core.data.RepoSort
import com.dsh.giteelite.core.data.SearchType
import com.dsh.giteelite.core.data.UserSort
import com.dsh.giteelite.core.data.IssueSort
import com.dsh.giteelite.core.model.Issue
import com.dsh.giteelite.core.model.SearchResult
import com.dsh.giteelite.core.model.User
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.IssueRow
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.RepoCard
import com.dsh.giteelite.core.ui.OneShotRepoCard
import com.dsh.giteelite.core.ui.SelectionSheet
import com.dsh.giteelite.core.ui.SheetOption
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val submitted: String = "",
    val type: SearchType = SearchType.REPOS,
    val sort: RepoSort = RepoSort.BEST,
    val language: String? = null,
    val userSort: UserSort = UserSort.BEST,
    val issueSort: IssueSort = IssueSort.BEST,
    val issueState: String? = null,
    val issueLabel: String = "",
    val issueAuthor: String = "",
    val issueAssignee: String = "",
    val results: SearchResult = SearchResult(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val stale: Boolean = false,
    val searched: Boolean = false,
    val page: Int = 1,
    val hasMore: Boolean = false,
)

val COMMON_LANGUAGES = listOf(
    "Java", "Python", "JavaScript", "TypeScript", "Go", "Kotlin", "C", "C++", "C#", "Rust",
    "Swift", "Dart", "PHP", "Ruby", "Shell", "HTML", "CSS", "Vue", "Dockerfile", "其他",
)

class SearchViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as GiteeLiteApp).graph
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun setQuery(q: String) {
        _state.update { it.copy(query = q, error = if (it.error?.isNotBlank() == true) null else it.error) }
    }

    fun clear() {
        job?.cancel()
        val cur = _state.value
        _state.value = SearchUiState(
            type = cur.type, sort = cur.sort, language = cur.language,
            userSort = cur.userSort, issueSort = cur.issueSort, issueState = cur.issueState,
            issueLabel = cur.issueLabel, issueAuthor = cur.issueAuthor, issueAssignee = cur.issueAssignee,
        )
    }

    fun setType(type: SearchType) {
        if (_state.value.type == type) return
        _state.update { it.copy(type = type, results = SearchResult(), searched = false, error = null, hasMore = false) }
        if (_state.value.submitted.isNotBlank()) submit(_state.value.submitted)
    }

    fun setSort(sort: RepoSort) {
        if (_state.value.sort == sort) return
        _state.update { it.copy(sort = sort) }
        if (_state.value.searched) submit(_state.value.submitted)
    }

    fun setLanguage(lang: String?) {
        if (_state.value.language == lang) return
        _state.update { it.copy(language = lang) }
        if (_state.value.searched) submit(_state.value.submitted)
    }

    fun setUserSort(sort: UserSort) {
        if (_state.value.userSort == sort) return
        _state.update { it.copy(userSort = sort) }
        if (_state.value.searched) submit(_state.value.submitted)
    }

    fun setIssueSort(sort: IssueSort) {
        if (_state.value.issueSort == sort) return
        _state.update { it.copy(issueSort = sort) }
        if (_state.value.searched) submit(_state.value.submitted)
    }

    fun setIssueState(state: String?) {
        if (_state.value.issueState == state) return
        _state.update { it.copy(issueState = state) }
        if (_state.value.searched) submit(_state.value.submitted)
    }

    fun setIssueFilters(label: String, author: String, assignee: String) {
        _state.update { it.copy(issueLabel = label.trim(), issueAuthor = author.trim(), issueAssignee = assignee.trim()) }
        if (_state.value.searched) submit(_state.value.submitted)
    }

    fun submit(explicit: String? = null) {
        val q = (explicit ?: _state.value.query).trim()
        if (q.isBlank()) return
        job?.cancel()
        graph.store.addSearchHistory(q)
        _state.update {
            it.copy(
                query = q, submitted = q, searched = true, loading = true, loadingMore = false,
                error = null, page = 1, results = SearchResult(), stale = false,
            )
        }
        launchSearch(page = 1, append = false)
    }

    fun retry() {
        if (_state.value.submitted.isNotBlank()) submit(_state.value.submitted)
    }

    fun loadMore() {
        val s = _state.value
        if (!s.hasMore || s.loading || s.loadingMore) return
        _state.update { it.copy(loadingMore = true, error = null) }
        launchSearch(page = s.page + 1, append = true)
    }

    private fun launchSearch(page: Int, append: Boolean) {
        val snapshot = _state.value
        job = viewModelScope.launch {
            try {
                val cached: Cached<SearchResult> = graph.repo.search(
                    type = snapshot.type,
                    query = snapshot.submitted,
                    sort = snapshot.sort,
                    language = snapshot.language,
                    userSort = snapshot.userSort,
                    issueSort = snapshot.issueSort,
                    issueState = snapshot.issueState,
                    issueLabel = snapshot.issueLabel.takeIf { it.isNotBlank() },
                    issueAuthor = snapshot.issueAuthor.takeIf { it.isNotBlank() },
                    issueAssignee = snapshot.issueAssignee.takeIf { it.isNotBlank() },
                    page = page,
                    force = true,
                )
                val res = cached.value
                _state.update { cur ->
                    if (cur.submitted != snapshot.submitted || cur.type != snapshot.type || cur.sort != snapshot.sort ||
                        cur.language != snapshot.language || cur.userSort != snapshot.userSort || cur.issueSort != snapshot.issueSort ||
                        cur.issueState != snapshot.issueState || cur.issueLabel != snapshot.issueLabel ||
                        cur.issueAuthor != snapshot.issueAuthor || cur.issueAssignee != snapshot.issueAssignee
                    ) cur
                    else {
                        val merged = if (append) SearchResult(
                            repos = (cur.results.repos + res.repos).distinctBy { it.fullName },
                            users = (cur.results.users + res.users).distinctBy { it.login },
                            issues = (cur.results.issues + res.issues).distinctBy { it.htmlUrl.ifBlank { it.number } },
                            totalCount = res.totalCount ?: cur.results.totalCount,
                            hasMore = res.hasMore,
                        ) else res
                        cur.copy(
                            results = merged, loading = false, loadingMore = false,
                            error = null, stale = cached.isStale, page = page, hasMore = res.hasMore,
                        )
                    }
                }
            } catch (e: ApiException) {
                _state.update { cur ->
                    if (cur.submitted != snapshot.submitted) cur
                    else cur.copy(loading = false, loadingMore = false, error = e.userMessage)
                }
            } catch (e: Exception) {
                _state.update { cur -> cur.copy(loading = false, loadingMore = false, error = "搜索失败：${e.message ?: "未知错误"}") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchRoot(vm: AppViewModel) {
    val account by vm.account.collectAsStateWithLifecycle()
    val svm: SearchViewModel = viewModel(key = "search_${account?.login ?: "anon"}")
    val state by svm.state.collectAsStateWithLifecycle()
    val history by vm.searchHistory.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = rememberAppHaptics()
    var showLangSheet by remember { mutableStateOf(false) }
    var showIssueFilter by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // 从其他入口带查询词进入
        val pending = vm.consumePendingSearchQuery()
        if (!pending.isNullOrBlank()) {
            svm.setQuery(pending)
            svm.submit(pending)
        }
        // 进入搜索页自动聚焦
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(vm.searchFocusTick) {
        if (vm.searchFocusTick > 0) {
            val pending = vm.consumePendingSearchQuery()
            if (!pending.isNullOrBlank()) {
                svm.setQuery(pending)
                svm.submit(pending)
            }
            runCatching { focusRequester.requestFocus() }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("搜索", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 10.dp))
                OutlinedTextField(
                    value = state.query,
                    onValueChange = svm::setQuery,
                    placeholder = { Text("搜索 Gitee 仓库、用户、Issue") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { svm.clear() }) { Icon(Icons.Default.Clear, contentDescription = "清空") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        svm.submit()
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
                // 结果类型
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchType.entries.forEach { t ->
                        FilterChip(
                            selected = state.type == t,
                            onClick = { haptics.tick(); svm.setType(t) },
                            label = { Text(t.label) },
                        )
                    }
                }
                if (state.type == SearchType.REPOS) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                        items(RepoSort.entries.toList()) { sort ->
                            FilterChip(selected = state.sort == sort, onClick = { haptics.tick(); svm.setSort(sort) }, label = { Text(sort.label) })
                        }
                        item {
                            FilterChip(
                                selected = state.language != null,
                                onClick = { haptics.tick(); showLangSheet = true },
                                label = { Text("语言：${state.language ?: "全部"}") },
                            )
                        }
                    }
                } else if (state.type == SearchType.USERS) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                        items(UserSort.entries.toList()) { sort ->
                            FilterChip(selected = state.userSort == sort, onClick = { haptics.tick(); svm.setUserSort(sort) }, label = { Text(sort.label) })
                        }
                    }
                } else if (state.type == SearchType.ISSUES) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                        items(IssueSort.entries.toList()) { sort ->
                            FilterChip(selected = state.issueSort == sort, onClick = { haptics.tick(); svm.setIssueSort(sort) }, label = { Text(sort.label) })
                        }
                        item {
                            FilterChip(selected = state.issueState == null, onClick = { haptics.tick(); svm.setIssueState(null) }, label = { Text("全部状态") })
                        }
                        item {
                            FilterChip(selected = state.issueState == "open", onClick = { haptics.tick(); svm.setIssueState("open") }, label = { Text("开启") })
                        }
                        item {
                            FilterChip(selected = state.issueState == "closed", onClick = { haptics.tick(); svm.setIssueState("closed") }, label = { Text("已关闭") })
                        }
                        item {
                            val hasExtra = state.issueLabel.isNotBlank() || state.issueAuthor.isNotBlank() || state.issueAssignee.isNotBlank()
                            FilterChip(selected = hasExtra, onClick = { haptics.tick(); showIssueFilter = true }, label = { Text(if (hasExtra) "筛选（已设置）" else "标签/作者/负责人") })
                        }
                    }
                }
            }

            when {
                state.loading -> {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text("正在搜索「${state.submitted}」…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                state.error != null && state.results.repos.isEmpty() && state.results.users.isEmpty() && state.results.issues.isEmpty() && !state.loadingMore -> {
                    ErrorState(message = state.error ?: "", title = "搜索失败", onRetry = svm::retry)
                }
                !state.searched -> {
                    SearchHistoryArea(
                        history = history,
                        onPick = { term ->
                            svm.setQuery(term)
                            keyboard?.hide()
                            svm.submit(term)
                        },
                        onClear = { vm.store.clearSearchHistory() },
                        onRemove = { vm.store.removeSearchHistory(it) },
                    )
                }
                else -> {
                    val isEmpty = state.results.repos.isEmpty() && state.results.users.isEmpty() && state.results.issues.isEmpty()
                    if (isEmpty && !state.loadingMore) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyState(
                                title = "没有找到结果",
                                message = when (state.type) {
                                    SearchType.REPOS -> "没有匹配的仓库，换个关键词试试，或切换用户 / Issue 搜索。"
                                    SearchType.USERS -> "没有匹配的用户，换个关键词试试。"
                                    SearchType.ISSUES -> "没有匹配的 Issue，换个关键词试试；PR / 提交搜索暂不支持（Gitee 无公开接口）。"
                                },
                            )
                            if (state.type == SearchType.REPOS) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TextButton(onClick = { haptics.tick(); svm.setType(SearchType.USERS) }) { Text("改搜用户") }
                                    TextButton(onClick = { haptics.tick(); svm.setType(SearchType.ISSUES) }) { Text("改搜 Issue") }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "「${state.submitted}」的结果" + (state.results.totalCount?.let { " · 共 $it 条" } ?: ""),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (state.stale) Text("缓存", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                }
                            }
                            when (state.type) {
                                SearchType.REPOS -> items(state.results.repos, key = { "sr_${it.fullName}" }) { repo ->
                                    Box(Modifier.padding(horizontal = 16.dp)) {
                                        OneShotRepoCard(
                                            vm = vm,
                                            repo = repo,
                                            onOwnerClick = { vm.navigate(Screen.UserProfile(repo.owner)) },
                                        )
                                    }
                                }
                                SearchType.USERS -> items(state.results.users, key = { "su_${it.login}" }) { user ->
                                    val card = rememberOneShotCard(vm, Screen.UserProfile(user.login))
                                    UserSearchCard(user, onClick = { card.launch() }, modifier = card.modifier)
                                }
                                SearchType.ISSUES -> items(state.results.issues, key = { "si_${it.htmlUrl}_${it.number}" }) { issue ->
                                    val target = remember(issue.htmlUrl) { parseIssueRepo(issue) }
                                    if (target != null) {
                                        val card = rememberOneShotCard(vm, Screen.IssueDetail(target.first, target.second, issue.number), 0.dp, MaterialTheme.colorScheme.background)
                                        IssueRow(issue = issue, showRepo = true, modifier = card.modifier, onClick = { card.launch() })
                                    } else {
                                        IssueRow(issue = issue, showRepo = true, onClick = {
                                            haptics.tick()
                                            if (issue.htmlUrl.isNotBlank()) context.openInBrowser(issue.htmlUrl)
                                        })
                                    }
                                }
                            }
                            item {
                                LoadMoreFooter(
                                    loading = state.loadingMore,
                                    error = state.error,
                                    hasMore = state.hasMore,
                                    onRetry = { svm.loadMore() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showIssueFilter) {
        var label by remember { mutableStateOf(state.issueLabel) }
        var author by remember { mutableStateOf(state.issueAuthor) }
        var assignee by remember { mutableStateOf(state.issueAssignee) }
        AlertDialog(
            onDismissRequest = { showIssueFilter = false },
            title = { Text("Issue 筛选") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("标签（label）") }, singleLine = true)
                    OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("创建者（username）") }, singleLine = true)
                    OutlinedTextField(value = assignee, onValueChange = { assignee = it }, label = { Text("负责人（username）") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showIssueFilter = false
                    haptics.tick()
                    svm.setIssueFilters(label, author, assignee)
                }) { Text("应用") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showIssueFilter = false
                    svm.setIssueFilters("", "", "")
                }) { Text("清空") }
            },
        )
    }

    if (showLangSheet) {
        val options = listOf(SheetOption("", "全部", selected = state.language == null)) +
            COMMON_LANGUAGES.map { SheetOption(it, it, selected = state.language == it) }
        SelectionSheet(
            title = "选择语言",
            options = options,
            searchable = true,
            onDismiss = { showLangSheet = false },
            onSelect = { opt ->
                showLangSheet = false
                haptics.tick()
                svm.setLanguage(opt.value.ifBlank { null })
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHistoryArea(history: List<String>, onPick: (String) -> Unit, onClear: () -> Unit, onRemove: (String) -> Unit) {
    val haptics = rememberAppHaptics()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("搜索历史", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (history.isNotEmpty()) TextButton(onClick = onClear) { Text("清空") }
        }
        if (history.isEmpty()) {
            Text(
                "输入关键词后按回车或键盘上的搜索键。支持仓库、用户、Issue 搜索；Gitee 无公开 PR / 提交 / 全站代码搜索接口，也不支持 GitHub 式限定符。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                history.forEach { term ->
                    InputChip(
                        selected = false,
                        onClick = { haptics.tick(); onPick(term) },
                        label = { Text(term, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = "删除搜索历史 $term",
                                modifier = Modifier.size(16.dp).clickable { haptics.tick(); onRemove(term) },
                            )
                        },
                    )
                }
            }
        }
        Text(
            "提示：搜索接口需要令牌；Gitee 对请求频率有限制，请勿快速重复搜索。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun UserSearchCard(user: User, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(modifier)) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(user.avatarUrl, user.login, 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(user.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@${user.login}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                if (user.bio.isNotBlank()) {
                    Text(user.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun parseIssueRepo(issue: Issue): Pair<String, String>? {
    val m = Regex("gitee\\.com/([^/]+)/([^/]+)/issues/").find(issue.htmlUrl) ?: return null
    return m.groupValues[1] to m.groupValues[2].removeSuffix(".git")
}

