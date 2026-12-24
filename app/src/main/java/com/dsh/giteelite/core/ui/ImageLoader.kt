package com.dsh.giteelite.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** 轻量图片加载：内存 LRU + 磁盘缓存 + OkHttp；仅对 gitee.com/raw 路径附带令牌。 */
object ImageLoader {
    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile private var diskDir: File? = null
    @Volatile private var tokenProvider: (() -> String?)? = null

    fun init(cacheDir: File, token: () -> String?) {
        diskDir = cacheDir
        tokenProvider = token
        cacheDir.mkdirs()
    }

    fun memoryGet(url: String): ImageBitmap? = memory.get(url)?.asImageBitmap()

    fun clearMemory() {
        memory.evictAll()
    }

    private fun fileName(url: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val hash = md.digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return hash.take(40)
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        val maxDim = 1600
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
        val real = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return try { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, real) } catch (_: Exception) { null }
    }

    suspend fun load(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        memory.get(url)?.let { return@withContext it.asImageBitmap() }
        val dir = diskDir
        val file = if (dir != null) File(dir, fileName(url)) else null
        val bytes: ByteArray = try {
            if (file != null && file.isFile && file.length() > 0) {
                file.readBytes()
            } else {
                val builder = Request.Builder().url(url).header("User-Agent", "GiteeLite/0.1.0 (Android)")
                val uri = url.toHttpUrlOrNull()
                if (uri != null && uri.host == "gitee.com" && uri.encodedPath.contains("/raw/")) {
                    tokenProvider?.invoke()?.takeIf { it.isNotBlank() }?.let { builder.header("Authorization", "Bearer $it") }
                }
                client.newCall(builder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.bytes() ?: return@withContext null
                    if (body.size > 15 * 1024 * 1024) return@withContext null
                    if (file != null) runCatching { file.writeBytes(body) }
                    body
                }
            }
        } catch (_: Exception) { null } ?: return@withContext null
        val bmp = decode(bytes) ?: return@withContext null
        memory.put(url, bmp)
        bmp.asImageBitmap()
    }
}

@Composable
fun NetImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp),
    background: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = ImageLoader.memoryGet(url), key1 = url) {
        if (value == null) value = ImageLoader.load(url)
    }
    Box(modifier = modifier.clip(shape).background(background), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = contentDescription, contentScale = contentScale, modifier = Modifier.matchParentSize())
        }
    }
}

@Composable
fun Avatar(url: String?, name: String, size: Dp = 36.dp) {
    val initial = name.trim().take(1).uppercase().ifBlank { "?" }
    val bg = MaterialTheme.colorScheme.secondaryContainer
    val fg = MaterialTheme.colorScheme.onSecondaryContainer
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(initial, color = fg, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.42f).sp)
        if (!url.isNullOrBlank()) {
            NetImage(url = url, contentDescription = name, modifier = Modifier.size(size), shape = CircleShape, background = androidx.compose.ui.graphics.Color.Transparent)
        }
    }
}
