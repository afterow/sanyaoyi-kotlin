package com.afterow.sanyaoyi.update

import org.json.JSONObject
import java.util.Locale

/**
 * 版本号比较：按数字段逐位比，段数不同时缺位按 0（1.22.0 比 1.21.9 新）。
 *
 * 预览版（如 `1.22.6-rc1`）的版本段带非数字尾巴，取前导数字参与排序：
 * 1.22.6-rc1 比 1.22.5 新，但比 1.22.6 旧，所以预发布用户会被提示升级到正式版，
 * 而正式版用户不会被 rc 拉回去（否则 rc 的 releases/latest 会把整机用户降级）。
 */
object Versions {

    fun normalize(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    /** 每段的数字主干："6-rc1" → 6，解析不出 → 0 */
    private fun segments(version: String): List<Int> =
        normalize(version).split('.').map { seg ->
            NumericPrefix.find(seg)?.value?.toIntOrNull() ?: 0
        }

    /** 版本段里存在非纯数字（1.22.6-rc1 / 1.23.0-beta）即视为预览版 */
    private fun isPrerelease(version: String): Boolean =
        normalize(version).split('.').any { seg -> !seg.matches(FullNumber) }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = segments(candidate)
        val b = segments(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrNull(i) ?: 0
            val y = b.getOrNull(i) ?: 0
            if (x != y) return x > y
        }
        // 数字主干完全相同：预览版 → 正式版 算升级，其余都不算
        return isPrerelease(current) && !isPrerelease(candidate)
    }

    private val NumericPrefix = Regex("^\\d+")
    private val FullNumber = Regex("^\\d+$")
}

/**
 * 一次更新检查得到的候选版本。
 *
 * [urls] 是同一个 APK 的多条下载地址（GitHub 直连在前、镜像在后），
 * 下载器按顺序尝试，任意一条成功即止。[md5] 与 [sha256] 至少有一个非空才允许安装。
 */
data class UpdateInfo(
    val version: String,
    val apkName: String,
    val sizeBytes: Long? = null,
    val md5: String? = null,
    val sha256: String? = null,
    val notes: String? = null,
    val urls: List<String> = emptyList(),
    /** 校验值来源，用于在弹层里显示「取自 Release 正文」 */
    val digestSource: String = ""
) {
    val hasDigest: Boolean get() = !md5.isNullOrBlank() || !sha256.isNullOrBlank()

    val sizeText: String
        get() = sizeBytes?.takeIf { it > 0 }?.let(::humanSize) ?: "大小未知"

    companion object {
        /** 产物固定叫 sanyao-<版本>.apk，与 CI 重命名规则一致 */
        fun apkNameFor(version: String): String = "sanyao-${Versions.normalize(version)}.apk"

        fun humanSize(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format(Locale.ROOT, "%.0f KB", kb)
            return String.format(Locale.ROOT, "%.1f MB", kb / 1024.0)
        }
    }
}

/** Release 正文的兜底解析：CI 会把 MD5 / SHA256 写进正文，API 拿不到附件时用它校验 */
object ReleaseNotes {

    private val MD5_RE = Regex("MD5[:：]\\s*`?([0-9a-fA-F]{32})`?")
    private val SHA_RE = Regex("SHA256[:：]\\s*`?([0-9a-fA-F]{64})`?")

    fun md5(body: String?): String? = body?.let { MD5_RE.find(it)?.groupValues?.get(1)?.lowercase(Locale.ROOT) }

    fun sha256(body: String?): String? = body?.let { SHA_RE.find(it)?.groupValues?.get(1)?.lowercase(Locale.ROOT) }

    /** 取「变更日志」之后的内容做更新说明，去掉 markdown 标题与行首列表符 */
    fun notes(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val tail = body.substringAfter("### 变更日志", body)
        val cleaned = tail.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("###") }
            .map { it.removePrefix("- ").removePrefix("* ") }
            .take(8)
            .joinToString("\n")
            .trim()
        return cleaned.ifBlank { null }
    }
}
