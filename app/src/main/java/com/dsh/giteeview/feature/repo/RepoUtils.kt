package com.dsh.giteeview.feature.repo

import com.dsh.giteeview.core.model.Repo
import java.net.URLEncoder

fun encodeUrlPath(path: String): String = path.split('/').joinToString("/") {
    URLEncoder.encode(it, "UTF-8").replace("+", "%20")
}

fun encodeRef(ref: String): String = ref.split('/').joinToString("/") {
    URLEncoder.encode(it, "UTF-8").replace("+", "%20")
}

fun rawFileUrl(repo: Repo, ref: String, path: String): String =
    "https://gitee.com/${repo.fullName}/raw/${encodeRef(ref)}/${encodeUrlPath(path)}"

fun blobFileUrl(repo: Repo, ref: String, path: String): String =
    "${repo.webUrl}/blob/${encodeRef(ref)}/${encodeUrlPath(path)}"

fun normalizeRelativePath(baseDir: String, rel: String): String {
    val parts = mutableListOf<String>()
    (baseDir.split('/') + rel.split('/')).forEach { p ->
        when {
            p.isBlank() || p == "." -> Unit
            p == ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else -> parts.add(p)
        }
    }
    return parts.joinToString("/")
}

/** 将 README/Issue 正文中的相对链接解析为 Gitee 网页绝对地址。 */
fun resolveRepoLink(repo: Repo, ref: String, baseDir: String, raw: String): String {
    val link = raw.trim()
    if (link.isBlank()) return ""
    if (link.startsWith("http://") || link.startsWith("https://") || link.startsWith("mailto:")) return link
    if (link.startsWith("#")) return repo.webUrl + link
    val suffixIdx = link.indexOfFirst { it == '#' || it == '?' }
    val pathPart = if (suffixIdx >= 0) link.substring(0, suffixIdx) else link
    val suffix = if (suffixIdx >= 0) link.substring(suffixIdx) else ""
    val normalized = if (pathPart.startsWith("/")) normalizeRelativePath("", pathPart.removePrefix("/"))
    else normalizeRelativePath(baseDir, pathPart)
    return "${repo.webUrl}/blob/${encodeRef(ref)}/$normalized$suffix"
}

/** 将 Markdown 图片地址解析为可加载的 Gitee raw 地址。 */
fun resolveRepoImage(repo: Repo, ref: String, baseDir: String, raw: String): String {
    val src = raw.trim()
    if (src.isBlank()) return ""
    if (src.startsWith("data:")) return ""
    if (src.startsWith("http://") || src.startsWith("https://")) return src
    if (src.startsWith("//")) return "https:$src"
    val pathPart = src.substringBefore('?').substringBefore('#')
    val normalized = if (pathPart.startsWith("/")) normalizeRelativePath("", pathPart.removePrefix("/"))
    else normalizeRelativePath(baseDir, pathPart)
    return rawFileUrl(repo, ref, normalized)
}
