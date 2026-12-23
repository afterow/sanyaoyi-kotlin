package com.afterow.sanyaoyi.update

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * APK 校验：摘要（MD5 / SHA-256）、包名、签名证书指纹。
 *
 * 摘要证明「文件没被截断或换包」，签名指纹证明「这个 APK 与已装的自己是同一把私钥签的」——
 * 后者才是真正的防投毒：镜像站就算改了文件，也拿不到签名私钥。
 */
object ApkVerify {

    sealed interface Result {
        data class Ok(val md5: String, val sha256: String) : Result

        data class Failed(val reason: String) : Result
    }

    fun digest(file: File, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it) }
    }

    fun sha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { String.format(Locale.ROOT, "%02x", it) }
    }

    /** 当前已安装自身的签名证书指纹，全部小写十六进制 */
    fun selfSignatures(context: Context): List<String> = runCatching {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
        info.signingInfo?.apkContentsSigners?.map { sha256(it.toByteArray()) }.orEmpty()
    }.getOrDefault(emptyList())

    /** 磁盘上待装 APK 的签名证书指纹 */
    fun archiveSignatures(context: Context, apk: File): List<String> = runCatching {
        val info = context.packageManager.getPackageArchiveInfo(
            apk.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES
        ) ?: return emptyList()
        info.signingInfo?.apkContentsSigners?.map { sha256(it.toByteArray()) }.orEmpty()
    }.getOrDefault(emptyList())

    /**
     * 完整校验：大小 → MD5 → SHA-256 → 包名 → 签名指纹。
     * 任一环节不符即失败，调用方不得继续安装。
     */
    fun verify(context: Context, apk: File, info: UpdateInfo): Result {
        if (!apk.isFile || apk.length() <= 0L) return Result.Failed("下载的文件不完整")

        val size = info.sizeBytes
        if (size != null && size > 0 && apk.length() != size) {
            return Result.Failed("文件大小不符（${UpdateInfo.humanSize(apk.length())} / 应为 ${UpdateInfo.humanSize(size)}）")
        }

        val md5 = digest(apk, "MD5")
        val sha256 = digest(apk, "SHA-256")
        val expectMd5 = info.md5?.lowercase(Locale.ROOT)
        if (!expectMd5.isNullOrBlank() && md5 != expectMd5) return Result.Failed("MD5 校验不通过")
        val expectSha = info.sha256?.lowercase(Locale.ROOT)
        if (!expectSha.isNullOrBlank() && sha256 != expectSha) return Result.Failed("SHA-256 校验不通过")
        if (!info.hasDigest) return Result.Failed("没有拿到官方校验值，无法确认文件完整")

        val archive = runCatching {
            context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        }.getOrNull() ?: return Result.Failed("这不是一个能解析的 APK")

        val archivePackage = archive.packageName
        if (archivePackage != null && archivePackage != context.packageName) {
            return Result.Failed("包名不符（$archivePackage）")
        }

        val mine = selfSignatures(context)
        val theirs = archiveSignatures(context, apk)
        if (theirs.isEmpty()) return Result.Failed("读不到 APK 的签名")
        if (mine.isNotEmpty() && mine.none { it in theirs }) return Result.Failed("签名与已安装版本不一致")

        return Result.Ok(md5, sha256)
    }
}
