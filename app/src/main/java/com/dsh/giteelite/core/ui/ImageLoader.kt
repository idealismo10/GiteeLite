package com.dsh.giteelite.core.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** 轻量图片加载：内存 LRU + 磁盘缓存 + OkHttp；仅对 gitee.com/raw 路径附带令牌。 */
object ImageLoader {
    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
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

    private fun decode(bytes: ByteArray, url: String): Bitmap? {
        val path = url.substringBefore('?').substringBefore('#')
        if (SvgSniffer.looksLikeSvg(bytes) || path.endsWith(".svg", ignoreCase = true)) {
            decodeSvg(bytes)?.let { return it }
        }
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

    private fun decodeSvg(bytes: ByteArray): Bitmap? {
        return try {
            val svg = SVG.getFromInputStream(ByteArrayInputStream(bytes))
            var w = svg.documentWidth
            var h = svg.documentHeight
            if (w <= 0f || h <= 0f) {
                val vb = svg.documentViewBox
                if (vb != null && vb.width() > 0f && vb.height() > 0f) {
                    w = vb.width()
                    h = vb.height()
                }
            }
            val density = runCatching { Resources.getSystem().displayMetrics.density }.getOrDefault(2f)
            val (tw, th) = SvgSniffer.scaleDimensions(w, h, (density * 2.5f).coerceAtLeast(2f), 1600)
            val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            // AndroidSVG 遇到根节点带 width/height 且无 viewBox 时不会自动缩放到画布，
            // 需要先按 document 尺寸渲染，再通过 Canvas 缩放到位图大小。
            canvas.scale(tw / if (w > 0f) w else 300f, th / if (h > 0f) h else 150f)
            svg.renderToCanvas(canvas, RectF(0f, 0f, if (w > 0f) w else 300f, if (h > 0f) h else 150f))
            bmp
        } catch (_: Exception) { null }
    }

    /** 外链图片请求：网络异常或 5xx 时重试一次，4xx 直接失败。 */
    private fun fetch(url: String): ByteArray? {
        val uri: HttpUrl = url.toHttpUrlOrNull() ?: return null
        var attempt = 0
        while (attempt < 2) {
            attempt++
            try {
                val builder = Request.Builder().url(uri).header("User-Agent", "GiteeLite/0.1.0 (Android)")
                if (uri.host == "gitee.com" && uri.encodedPath.contains("/raw/")) {
                    tokenProvider?.invoke()?.takeIf { it.isNotBlank() }?.let { builder.header("Authorization", "Bearer $it") }
                }
                client.newCall(builder.build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.bytes() ?: return null
                        if (body.size > 15 * 1024 * 1024) return null
                        return body
                    }
                    if (resp.code !in 500..599) return null
                }
            } catch (_: Exception) {
                // 连接超时等网络异常，继续尝试下一次
            }
            if (attempt < 2) try { Thread.sleep(350) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        }
        return null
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
                val fetched = fetch(url) ?: return@withContext null
                if (file != null) try { file.writeBytes(fetched) } catch (_: Exception) { }
                fetched
            }
        } catch (_: Exception) { null } ?: return@withContext null
        val bmp = decode(bytes, url) ?: return@withContext null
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
    errorText: String? = null,
) {
    var failed by remember(url) { mutableStateOf(false) }
    val bitmap by produceState<ImageBitmap?>(initialValue = ImageLoader.memoryGet(url), key1 = url) {
        if (value == null) {
            val loaded = ImageLoader.load(url)
            value = loaded
            failed = loaded == null
        }
    }
    Box(modifier = modifier.clip(shape).background(background), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = contentDescription, contentScale = contentScale, modifier = Modifier.matchParentSize())
        } else if (failed && errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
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
