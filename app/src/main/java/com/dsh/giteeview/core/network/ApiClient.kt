package com.dsh.giteeview.core.network

import com.dsh.giteeview.BuildConfig
import com.dsh.giteeview.core.model.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** 统一的 API 异常。userMessage 可直接展示给用户，绝不包含令牌或请求 URL。 */
class ApiException(
    val statusCode: Int,
    val userMessage: String,
    val serverMessage: String? = null,
) : Exception(serverMessage ?: userMessage) {
    val isUnauthorized: Boolean get() = statusCode == 401
}

interface TokenProvider {
    fun currentToken(): String?
}

/**
 * Gitee v5 API 客户端。
 * 合规约束：V1 仅允许 GET；写请求白名单只有通知标记已读（PATCH/PUT /v5/notifications/threads*）。
 */
class GiteeApi(
    private val tokenProvider: TokenProvider,
    private val onUnauthorized: () -> Unit = {},
    baseUrl: String = "https://gitee.com/api/v5",
) {
    private val base = baseUrl.trimEnd('/')

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    companion object {
        val USER_AGENT: String = "GiteeView/${BuildConfig.VERSION_NAME} (Android; vivo X100s Pro)"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private fun isAllowedWrite(method: String, path: String): Boolean {
            if (method == "GET") return true
            if (method == "PATCH") return path.startsWith("/notifications/threads/") && path.removePrefix("/notifications/threads/").isNotBlank()
            if (method == "PUT") return path == "/notifications/threads"
            return false
        }
    }

    suspend fun getRaw(path: String, params: Map<String, String?> = emptyMap()): String {
        val req = buildRequest("GET", path, params, null)
        return executeRaw(req)
    }

    suspend fun getJson(path: String, params: Map<String, String?> = emptyMap()): JsonElement {
        return try {
            AppJson.parseToJsonElement(getRaw(path, params))
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException(0, "返回数据格式异常", e.message)
        }
    }

    /** 仅通知接口允许调用。 */
    suspend fun patchNotificationRead(id: String): JsonElement {
        val req = buildRequest("PATCH", "/notifications/threads/$id", emptyMap(), "{}")
        return parseOrNull(executeRaw(req))
    }

    /** 仅通知接口允许调用。ids 为空表示全部标为已读。 */
    suspend fun putNotificationsRead(ids: List<String>?): JsonElement {
        val params = if (ids.isNullOrEmpty()) emptyMap() else mapOf("ids" to ids.joinToString(","))
        val req = buildRequest("PUT", "/notifications/threads", params, "{}")
        return parseOrNull(executeRaw(req))
    }

    private fun parseOrNull(raw: String): JsonElement = try {
        if (raw.isBlank()) JsonNull else AppJson.parseToJsonElement(raw)
    } catch (_: Exception) {
        JsonNull
    }

    private fun buildRequest(method: String, path: String, params: Map<String, String?>, jsonBody: String?): Request {
        check(isAllowedWrite(method, path)) { "V1 只读约束：禁止 $method $path" }
        val urlBuilder = (base + path).toHttpUrl().newBuilder()
        params.forEach { (k, v) ->
            if (v != null) urlBuilder.addQueryParameter(k, v)
        }
        val builder = Request.Builder()
            .url(urlBuilder.build().toString())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
        val token = tokenProvider.currentToken()
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        when (method) {
            "GET" -> builder.get()
            else -> builder.method(method, (jsonBody ?: "{}").toRequestBody(JSON_MEDIA))
        }
        return builder.build()
    }

    private suspend fun executeRaw(request: Request): String = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw mapError(resp.code, body)
                body
            }
        } catch (e: ApiException) {
            if (e.statusCode == 401) onUnauthorized()
            throw e
        } catch (e: SocketTimeoutException) {
            throw ApiException(-2, "请求超时，请检查网络后重试")
        } catch (e: UnknownHostException) {
            throw ApiException(-3, "网络不可用，请检查网络连接")
        } catch (e: IOException) {
            throw ApiException(-3, "网络连接失败，请检查网络后重试", e.message)
        }
    }

    private fun mapError(code: Int, body: String): ApiException {
        val server = extractServerMessage(body)
        val msg = when {
            code == 401 -> "令牌无效或已过期，请重新登录"
            code == 429 || (code == 403 && isRateLimitText(server)) -> "请求过于频繁，请稍后再试"
            code == 403 -> "没有权限访问该内容（HTTP 403）"
            code == 404 -> "内容不存在或无权访问（HTTP 404）"
            code in 500..599 -> "Gitee 服务异常（HTTP $code），请稍后再试"
            else -> "请求失败（HTTP $code）"
        }
        return ApiException(code, msg, server?.takeIf { it.isNotBlank() }?.take(300))
    }

    private fun isRateLimitText(s: String?): Boolean {
        if (s.isNullOrBlank()) return false
        val t = s.lowercase()
        return t.contains("rate") || t.contains("limit") || t.contains("频繁") || t.contains("too many")
    }

    private fun extractServerMessage(body: String): String? {
        if (body.isBlank()) return null
        return try {
            val el = AppJson.parseToJsonElement(body)
            if (el is JsonObject) {
                jsonFirstString(el, "message") ?: jsonFirstString(el, "error") ?: el["messages"]?.let { m ->
                    when (m) {
                        is JsonArray -> m.mapNotNull { (it as? JsonPrimitive)?.content }.joinToString("; ")
                        is JsonPrimitive -> m.content
                        else -> null
                    }
                }
            } else null
        } catch (_: Exception) {
            if (body.startsWith("<")) null else body.take(120)
        }
    }

    private fun jsonFirstString(o: JsonObject, key: String): String? = o[key]?.let { (it as? JsonPrimitive)?.content }
}

/** 仅用于单元测试的 JSON 形状判断辅助，避免依赖 Android。 */
fun jsonShapeName(el: JsonElement): String = when (el) {
    is JsonObject -> "object"
    is JsonArray -> "array"
    JsonNull -> "null"
    else -> "primitive"
}
