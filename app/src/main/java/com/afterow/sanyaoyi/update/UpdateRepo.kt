package com.afterow.sanyaoyi.update

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * GitHub Releases 的读取与地址拼装，没有任何自建服务器。
 *
 * 读取顺序：API 直连 → Releases 页面重定向（拿 tag）→ 镜像代理页面。
 * 版本号与校验值都取自 Release 本身（tag + 正文里的 MD5/SHA256），不依赖额外清单文件。
 * 下载地址：直连与镜像一起给出，先测速再决定谁先上，最后按分片并发下载。
 */
object UpdateRepo {

    const val OWNER = "afterow"
    const val REPO = "sanyaoyi-kotlin"

    const val REPO_URL = "https://github.com/afterow/sanyaoyi-kotlin"
    const val RELEASES_URL = "$REPO_URL/releases"
    private const val API_LATEST = "https://api.github.com/repos/afterow/sanyaoyi-kotlin/releases/latest"

    /**
     * 常用 GitHub 代理镜像，只改前缀，后面仍是标准 github.com 路径。
     * 这里的顺序只是兜底：真下载前会并发试读测速，按实测速度重排，
     * 所以慢的、挂掉的镜像留着也不会拖后腿（挂掉的会被排到最后）。
     */
    val MIRRORS = listOf(
        "https://gh-proxy.org/",
        "https://ghfile.geekertao.top/",
        "https://ghproxy.net/",
        "https://gh-proxy.com/",
        "https://ghfast.top/",
        "https://hub.gitmirror.com/",
        "https://gh.llkk.cc/",
        "https://github.moeyy.xyz/",
    )

    /** 下载源偏好：自动（直连失败才用镜像）/ 只直连 / 镜像优先 */
    enum class Source(val key: String, val label: String) {
        AUTO("auto", "自动"),
        GITHUB("github", "GitHub 直连"),
        MIRROR("mirror", "镜像优先");

        companion object {
            fun of(key: String?): Source = entries.firstOrNull { it.key == key } ?: AUTO
        }
    }

    data class Latest(val version: String, val body: String?)

    /** 读最新版本号与 Release 正文；三种途径都失败返回 null */
    fun fetchLatest(): Latest? {
        viaApi()?.let { return it }
        viaWebRedirect(null)?.let { return Latest(it, null) }
        for (mirror in MIRRORS) {
            viaWebRedirect(mirror)?.let { return Latest(it, null) }
        }
        return null
    }

    /** 组装 APK 的多条下载地址：按下载源偏好排列，自动模式直连在前 */
    fun downloadUrls(version: String, apkName: String, source: Source): List<String> {
        val direct = "https://github.com/afterow/sanyaoyi-kotlin/releases/download/v${Versions.normalize(version)}/$apkName"
        return candidateUrls(direct, source)
    }

    private fun candidateUrls(direct: String, source: Source): List<String> {
        val mirrors = MIRRORS.map { it + direct }
        return when (source) {
            Source.GITHUB -> listOf(direct)
            Source.MIRROR -> mirrors + direct
            Source.AUTO -> listOf(direct) + mirrors
        }
    }

    private fun viaApi(): Latest? = runCatching {
        val body = get(API_LATEST) ?: return null
        val obj = JSONObject(body)
        val tag = obj.optString("tag_name").trim()
        if (tag.isBlank()) return null
        Latest(Versions.normalize(tag), obj.optString("body"))
    }.getOrNull()

    /** 请求 releases/latest 但不跟随跳转，从 Location 里取 tag；镜像返回改写后的页面时也一样 */
    private fun viaWebRedirect(mirror: String?): String? = runCatching {
        val url = (mirror ?: "") + "$REPO_URL/releases/latest"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", "sanyaoyi-android")
            setRequestProperty("Accept", "text/html")
        }
        try {
            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            val fromLocation = location?.let { TAG_RE.find(it)?.groupValues?.get(1) }
            if (fromLocation != null) return Versions.normalize(fromLocation)
            if (code == HttpURLConnection.HTTP_OK) {
                TAG_RE.find(conn.url.toString())?.groupValues?.get(1)?.let { return Versions.normalize(it) }
            }
            null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun get(url: String, timeout: Int = TIMEOUT_MS): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeout
            readTimeout = timeout
            setRequestProperty("User-Agent", "sanyaoyi-android")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private val TAG_RE = Regex("/tag/(v?[0-9][^/?#\"']*)", RegexOption.IGNORE_CASE)

    private const val TIMEOUT_MS = 8000

    /** 供界面显示的小写短哈希：只留前 8 位，够辨认又不会把一屏占满 */
    fun shortHash(hash: String?): String {
        if (hash.isNullOrBlank()) return "—"
        return hash.take(8).lowercase(Locale.ROOT)
    }
}
