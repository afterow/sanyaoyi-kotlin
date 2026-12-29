package com.afterow.sanyaoyi.data

import android.content.Context
import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.core.content.edit
import com.afterow.sanyaoyi.security.SecretStore

/**
 * WebDAV 配置持久化。
 * 密码经 [SecretStore] 用 AndroidKeyStore 的 AES/GCM 密钥加密后存入应用私有
 * SharedPreferences（MODE_PRIVATE）；旧版本留下的明文仍可读，下次保存自动加密覆盖。
 *
 * v2：新增自定义文件夹名 [folder]，备份文件按时间戳命名后放入该文件夹。
 */
object WebDavConfig {
    private const val PREFS = "webdav"
    private const val KEY_URL = "url"
    private const val KEY_USER = "user"
    private const val KEY_PASSWORD = "password"
    private const val KEY_FOLDER = "folder"
    private const val KEY_OLD_FILENAME = "filename"

    const val DEFAULT_FOLDER = "sanyaoyi"

    data class Config(
        val url: String,
        val user: String,
        val password: String,
        val folder: String
    ) {
        val isValid: Boolean get() = url.isNotBlank() && user.isNotBlank()
        /** 规范化文件夹名：去首尾斜杠，默认 sanyaoyi */
        val normalizedFolder: String get() = folder.trim().trim('/').ifBlank { DEFAULT_FOLDER }
    }

    fun get(context: Context): Config {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // 兼容 v1：若存的是旧 filename 且无 folder，用旧值当文件夹名
        val folder = p.getString(KEY_FOLDER, null)
            ?: p.getString(KEY_OLD_FILENAME, DEFAULT_FOLDER) ?: DEFAULT_FOLDER
        return Config(
            url = p.getString(KEY_URL, "") ?: "",
            user = p.getString(KEY_USER, "") ?: "",
            password = SecretStore.get(p, KEY_PASSWORD),
            folder = folder
        )
    }

    fun save(context: Context, url: String, user: String, password: String, folder: String) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        SecretStore.put(p, KEY_PASSWORD, password)
        p.edit {
            putString(KEY_URL, url.trim().trimEnd('/'))
            putString(KEY_USER, user.trim())
            putString(KEY_FOLDER, folder.trim().trim('/').ifBlank { DEFAULT_FOLDER })
            remove(KEY_OLD_FILENAME)
        }
    }
}

/** 远端备份文件条目 */
data class RemoteBackup(val name: String, val lastModified: String, val size: Long)

/** WebDAV 客户端：仅负责传输，不关心备份内容格式。所有方法在后台线程调用。 */
object WebDavClient {

    class WebDavException(message: String) : Exception(message)

    /** 可注入的连接工厂，便于单元测试；生产为 null 走真实 HttpURLConnection */
    var connectionFactory: ((String) -> HttpURLConnection)? = null

    private val stampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    private fun open(url: String): HttpURLConnection =
        (connectionFactory?.invoke(url)
            ?: URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }

    private fun authHeader(config: WebDavConfig.Config): String {
        val token = Base64.encodeToString(
            "${config.user}:${config.password}".toByteArray(StandardCharsets.UTF_8),
            Base64.NO_WRAP
        )
        return "Basic $token"
    }

    private fun baseUrl(config: WebDavConfig.Config): String = config.url.trimEnd('/')

    private fun folderUrl(config: WebDavConfig.Config): String =
        "${baseUrl(config)}/${config.normalizedFolder}"

    /** 生成本次备份文件名：backup_yyyyMMdd_HHmmss.json */
    fun backupFileName(now: LocalDateTime = LocalDateTime.now()): String =
        "backup_${now.format(stampFormatter)}.json"

    /** 测试连通性与认证：OPTIONS 不改动任何文件 */
    fun testConnection(config: WebDavConfig.Config) {
        val conn = open(folderUrl(config))
        try {
            conn.requestMethod = "OPTIONS"
            conn.setRequestProperty("Authorization", authHeader(config))
            val code = conn.responseCode
            if (code >= 400) throw codeException(code)
        } finally {
            conn.disconnect()
        }
    }

    /** 确保文件夹存在：MKCOL，已存在(405/409)视为成功 */
    private fun ensureFolder(config: WebDavConfig.Config) {
        val conn = open(folderUrl(config))
        try {
            conn.requestMethod = "MKCOL"
            conn.setRequestProperty("Authorization", authHeader(config))
            val code = conn.responseCode
            if (code !in 200..299 && code != 405 && code != 409) throw codeException(code)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 上传备份：按时间戳命名，PUT 到自定义文件夹下。
     * @return 远端文件名
     */
    fun upload(config: WebDavConfig.Config, json: String, now: LocalDateTime = LocalDateTime.now()): String {
        require(config.isValid) { "请先填写 WebDAV 地址与用户名" }
        ensureFolder(config)
        val filename = backupFileName(now)
        val conn = open("${folderUrl(config)}/$filename")
        try {
            conn.requestMethod = "PUT"
            conn.setRequestProperty("Authorization", authHeader(config))
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.doOutput = true
            conn.outputStream.use { it.write(json.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) throw codeException(code)
            return filename
        } finally {
            conn.disconnect()
        }
    }

    /** 列出文件夹内的备份文件（PROPFIND Depth:1），按文件名倒序（最新在前） */
    fun listBackups(config: WebDavConfig.Config): List<RemoteBackup> {
        require(config.isValid) { "请先填写 WebDAV 地址与用户名" }
        val conn = open(folderUrl(config))
        try {
            conn.requestMethod = "PROPFIND"
            conn.setRequestProperty("Authorization", authHeader(config))
            conn.setRequestProperty("Depth", "1")
            val code = conn.responseCode
            if (code == 404) throw WebDavException("远端文件夹不存在，请先上传一次备份")
            if (code !in 200..299 && code != 207) throw codeException(code)
            val xml = conn.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { r ->
                    val sb = StringBuilder(); var line: String?
                    while (r.readLine().also { line = it } != null) sb.append(line).append('\n')
                    sb.toString()
                }
            }
            return parsePropfind(xml)
        } finally {
            conn.disconnect()
        }
    }

    /** 下载指定备份文件 */
    fun download(config: WebDavConfig.Config, filename: String): String {
        val conn = open("${folderUrl(config)}/$filename")
        try {
            conn.requestMethod = "GET"
            conn.setRequestProperty("Authorization", authHeader(config))
            val code = conn.responseCode
            if (code == 404) throw WebDavException("文件不存在")
            if (code !in 200..299) throw codeException(code)
            return conn.inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { r ->
                    val sb = StringBuilder(); var line: String?
                    while (r.readLine().also { line = it } != null) sb.append(line).append('\n')
                    sb.toString()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /** 解析 PROPFIND 的 multistatus XML，提取 .json 备份文件 */
    private fun parsePropfind(xml: String): List<RemoteBackup> {
        val result = mutableListOf<RemoteBackup>()
        val parser = Xml.newPullParser().apply { setInput(StringReader(xml)) }
        var href: String? = null
        var modified = ""
        var size = 0L
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.substringAfter(':')) {
                    "href" -> href = parser.nextText()
                    "getlastmodified" -> modified = parser.nextText()
                    "getcontentlength" -> size = parser.nextText().toLongOrNull() ?: 0
                }
            } else if (event == XmlPullParser.END_TAG && parser.name.substringAfter(':') == "response") {
                href?.let { raw ->
                    val name = java.net.URLDecoder.decode(raw.substringAfterLast('/'), "UTF-8")
                    if (name.startsWith("backup_") && name.endsWith(".json")) {
                        result.add(RemoteBackup(name, modified, size))
                    }
                }
                href = null; modified = ""; size = 0
            }
            event = parser.next()
        }
        return result.sortedByDescending { it.name }
    }

    private fun codeException(code: Int) = when (code) {
        401 -> WebDavException("用户名或密码错误")
        403 -> WebDavException("没有访问权限")
        404 -> WebDavException("地址或文件夹不存在，请检查 URL 与文件夹名")
        405 -> WebDavException("服务器不允许此操作")
        409 -> WebDavException("文件夹冲突，请检查文件夹名")
        else -> WebDavException("服务器返回 $code")
    }
}
