package com.dsh.giteeview

import android.app.Application
import android.content.Context
import com.dsh.giteeview.core.data.GiteeRepository
import com.dsh.giteeview.core.data.LocalStore
import com.dsh.giteeview.core.data.SecureTokenStore
import com.dsh.giteeview.core.network.GiteeApi
import com.dsh.giteeview.core.network.TokenProvider
import com.dsh.giteeview.core.ui.ImageLoader

class SessionTokenHolder : TokenProvider {
    @Volatile var token: String? = null
    @Volatile var pending: String? = null
    override fun currentToken(): String? = token ?: pending
}

class AppGraph(context: Context) {
    val tokenStore = SecureTokenStore(context)
    val store = LocalStore(context)
    val holder = SessionTokenHolder()

    @Volatile var onUnauthorized: (() -> Unit)? = null

    val api = GiteeApi(
        tokenProvider = holder,
        onUnauthorized = { onUnauthorized?.invoke() },
    )
    val repo = GiteeRepository(api, store)

    init {
        ImageLoader.init(store.imageCacheDir) { holder.currentToken() }
    }
}

class GiteeViewApp : Application() {
    lateinit var graph: AppGraph
        private set
    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
