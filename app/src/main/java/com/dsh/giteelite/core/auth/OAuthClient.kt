package com.dsh.giteelite.core.auth

import com.dsh.giteelite.core.model.AppJson
import com.dsh.giteelite.core.model.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class OAuthException(val userMessage: String) : Exception(userMessage)

data class OAuthRedirect(val code: String?, val state: String?, val error: String?, val errorDescription: String?)

/**
 * Gitee OAuth 2.0（Authorization Code）。
 * 需要在 https://gitee.com/oauth/applications 创建应用，并把回调地址设为
 * giteelite://oauth/callback；应用内填写 Client ID / Client Secret 后即可使用。
 * 2FA / Passkey 由 Gitee 官方授权页处理，本客户端不接触密码。
 */
object OAuthClient {
    const val AUTHORIZE_URL = "https://gitee.com/oauth/authorize"
    const val TOKEN_URL = "https://gitee.com/oauth/token"
    const val REDIRECT_URI = "giteelite://oauth/callback"
    const val SCOPES = "user_info projects issues pull_requests"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun buildAuthorizeUrl(clientId: String, state: String): String {
        return AUTHORIZE_URL.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId.trim())
            .addQueryParameter("redirect_uri", REDIRECT_URI)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("state", state)
            .addQueryParameter("scope", SCOPES)
            .build().toString()
    }

    fun parseRedirect(uri: String): OAuthRedirect? {
        if (!uri.startsWith(REDIRECT_URI, ignoreCase = true)) return null
        val query = uri.substringAfter('?', "")
        if (query.isBlank()) return null
        val map = query.split('&').mapNotNull { pair ->
            if (!pair.contains('=')) return@mapNotNull null
            val k = java.net.URLDecoder.decode(pair.substringBefore('='), "UTF-8")
            val v = java.net.URLDecoder.decode(pair.substringAfter('='), "UTF-8")
            k to v
        }.toMap()
        return OAuthRedirect(
            code = map["code"],
            state = map["state"],
            error = map["error"],
            errorDescription = map["error_description"],
        )
    }

    suspend fun exchangeToken(code: String, clientId: String, clientSecret: String): String = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("client_id", clientId.trim())
            .add("client_secret", clientSecret.trim())
            .add("redirect_uri", REDIRECT_URI)
            .build()
        val req = Request.Builder()
            .url(TOKEN_URL)
            .header("User-Agent", "GiteeLite (Android)")
            .header("Accept", "application/json")
            .post(form)
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = runCatching { AppJson.parseToJsonElement(body) as? JsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val desc = json?.str("error_description") ?: json?.str("error") ?: "HTTP ${resp.code}"
                    throw OAuthException("OAuth 授权失败：$desc")
                }
                val token = json?.str("access_token")
                if (token.isNullOrBlank()) throw OAuthException("OAuth 响应缺少 access_token")
                token
            }
        } catch (e: OAuthException) {
            throw e
        } catch (e: Exception) {
            throw OAuthException("OAuth 网络请求失败：${e.message ?: "请检查网络"}")
        }
    }
}
