package com.dsh.giteelite.core.data

import com.dsh.giteelite.core.model.AppJson
import com.dsh.giteelite.core.model.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val htmlUrl: String,
    val notes: String,
    val hasUpdate: Boolean,
)

object UpdateChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** 语义化版本比较：只比较数字段，忽略 v 前缀与 -pre 后缀。 */
    fun compareVersions(a: String, b: String): Int {
        fun parts(s: String): List<Int> = s.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://gitee.com/api/v5/repos/idealismo10/GiteeLite/releases/latest",
            "https://api.github.com/repos/idealismo10/GiteeLite/releases/latest",
        )
        var lastError: Exception? = null
        for (url in urls) {
            try {
                val req = Request.Builder().url(url)
                    .header("User-Agent", "GiteeLite/$currentVersion (Android)")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = IllegalStateException("HTTP ${resp.code}")
                        return@use
                    }
                    val json = AppJson.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject
                        ?: return@use
                    val tag = json.str("tag_name") ?: json.str("name") ?: return@use
                    val latest = tag.removePrefix("v").removePrefix("V")
                    val html = json.str("html_url") ?: ""
                    val notes = json.str("body") ?: ""
                    return@withContext UpdateInfo(
                        latestVersion = latest,
                        currentVersion = currentVersion,
                        htmlUrl = html,
                        notes = notes,
                        hasUpdate = compareVersions(latest, currentVersion) > 0,
                    )
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw IllegalStateException(lastError?.message ?: "无法连接更新服务器")
    }
}
