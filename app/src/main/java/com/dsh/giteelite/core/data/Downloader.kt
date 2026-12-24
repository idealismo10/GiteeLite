package com.dsh.giteelite.core.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class DownloadResult(val displayPath: String, val bytes: Long)

/**
 * 文件/Release 附件下载：OkHttp + 系统下载目录。
 * - Android 10+：MediaStore.Downloads/GiteeLite（无需存储权限）；
 * - Android 8/9：应用外部下载目录（无需存储权限）。
 * 仅对 gitee.com 域名附带当前账号令牌，便于下载私有仓库文件。
 */
object Downloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun sanitizeFileName(name: String): String {
        val cleaned = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\x00-\\x1F<>:\"|?*]"), "_")
            .trim().trimEnd('.')
            .ifBlank { "download.bin" }
        return if (cleaned.length > 120) cleaned.take(120) else cleaned
    }

    suspend fun download(
        context: Context,
        url: String,
        fileName: String,
        token: String?,
        onProgress: ((Long, Long) -> Unit)? = null,
    ): DownloadResult = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(fileName)
        val uri = url.toHttpUrlOrNull() ?: throw IllegalArgumentException("下载地址无效")
        val builder = Request.Builder().url(uri).header("User-Agent", "GiteeLite (Android)")
        if (uri.host.equals("gitee.com", true) || uri.host.endsWith(".gitee.com", true)) {
            if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException(if (resp.code == 404) "文件不存在或无权访问（404）" else "下载失败（HTTP ${resp.code}）")
            }
            val body = resp.body ?: throw IllegalStateException("下载响应为空")
            val total = body.contentLength()
            val app = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GiteeLite")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = app.contentResolver
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values) ?: throw IllegalStateException("无法创建下载文件")
                try {
                    var written = 0L
                    resolver.openOutputStream(itemUri)?.use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                written += n
                                onProgress?.invoke(written, total)
                            }
                            out.flush()
                        }
                    } ?: throw IllegalStateException("无法写入下载文件")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    DownloadResult("下载/GiteeLite/$safeName", written)
                } catch (e: Exception) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir, "GiteeLite").apply { mkdirs() }
                val outFile = File(dir, safeName)
                var written = 0L
                outFile.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                            onProgress?.invoke(written, total)
                        }
                    }
                }
                DownloadResult(outFile.absolutePath, written)
            }
        }
    }
}
