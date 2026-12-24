package com.afterow.sanyaoyi.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 更新流程编排：检查 → 下载 → 校验 → 拉起系统安装器。
 *
 * 网络与摘要计算都在 IO 线程，UI 只拿结果；下载按候选地址逐个尝试，
 * 校验不通过的文件立刻删掉，不给「装上去再说」留口子。
 */
object UpdateManager {

    private const val TAG = "UpdateManager"

    /** 小于这个大小的文件基本是错误页而不是 APK */
    private const val MIN_APK_BYTES = 512 * 1024L

    sealed interface Check {
        data class Newer(val info: UpdateInfo) : Check

        data object UpToDate : Check

        data object Failed : Check
    }

    sealed interface Download {
        data class Success(val apk: File, val md5: String, val sha256: String) : Download

        data class Failed(val reason: String) : Download
    }

    /**
     * 单测与截图渲染跑在 Robolectric 上，那里没有真实网络：
     * 关掉自动检查，避免测试里挂 8 秒超时，也保证样张可复现。真机不受影响。
     */
    fun autoCheckAllowed(): Boolean = !Build.FINGERPRINT.contains("robolectric", ignoreCase = true)

    fun versionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: ""

    fun updateDir(context: Context): File = File(context.cacheDir, "update").apply { mkdirs() }

    /**
     * 检查最新版本：读 latest 的 tag，校验值直接取 Release 正文里 CI 写好的 MD5 / SHA256。
     * 只有一次请求（API 拿不到时退到网页跳转或镜像），不再额外拉清单文件。
     */
    suspend fun check(context: Context): Check = withContext(Dispatchers.IO) {
        val current = versionName(context)
        val source = UpdatePrefs.source(context)
        val latest = UpdateRepo.fetchLatest() ?: return@withContext Check.Failed
        if (!Versions.isNewer(latest.version, current)) return@withContext Check.UpToDate

        val apkName = UpdateInfo.apkNameFor(latest.version)
        Check.Newer(
            UpdateInfo(
                version = latest.version,
                apkName = apkName,
                sizeBytes = null,
                md5 = ReleaseNotes.md5(latest.body),
                sha256 = ReleaseNotes.sha256(latest.body),
                notes = ReleaseNotes.notes(latest.body),
                urls = UpdateRepo.downloadUrls(latest.version, apkName, source),
                digestSource = "Release 正文"
            )
        )
    }

    /**
     * 先测速选源，再分片并发下载；整条通路都失败时退回单连接整包，逐个源试。
     *
     * 校验仍然只看 Release 正文里的 MD5/SHA-256 与签名证书，分片来自哪些源不影响结论：
     * 拼起来的文件要么整包对得上，要么直接删掉重来。
     */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): Download = withContext(Dispatchers.IO) {
        val dir = updateDir(context)
        val target = File(dir, info.apkName)
        if (info.urls.isEmpty()) return@withContext Download.Failed("没有可用的下载地址")

        val transport = HttpTransport()
        // 并发试读每个源，按实测速度重排：国内直连常被限速，写死的顺序会让用户一直等最慢的那个
        val ranked = runCatching {
            SourceProbe.rank(SourceProbe.measureAll(transport, info.urls))
        }.getOrDefault(info.urls)

        val total = info.sizeBytes?.takeIf { it > 0 }
            ?: ranked.firstNotNullOfOrNull { transport.totalSize(it).takeIf { size -> size > 0 } }
            ?: 0L

        val tmp = File(dir, "${info.apkName}.part")
        tmp.delete()
        var lastError = "没有可用的下载地址"

        if (total > 0) {
            val finished = runCatching {
                SegmentDownloader(transport).download(ranked, total, tmp, onProgress)
            }.getOrDefault(false)
            if (finished && tmp.length() == total) {
                target.delete()
                if (tmp.renameTo(target)) {
                    when (val verify = ApkVerify.verify(context, target, info)) {
                        is ApkVerify.Result.Ok ->
                            return@withContext Download.Success(target, verify.md5, verify.sha256)

                        is ApkVerify.Result.Failed -> {
                            Log.w(TAG, "分片下载校验失败: ${verify.reason}")
                            target.delete()
                            lastError = verify.reason
                        }
                    }
                } else {
                    tmp.delete()
                    lastError = "无法保存下载文件"
                }
            } else {
                tmp.delete()
                lastError = "分片下载未完成"
            }
        }

        // 兜底：拿不到总长或分片整条失败时，退回单连接整包，按测速顺序逐个源试
        for ((index, url) in ranked.withIndex()) {
            val part = File(dir, "${info.apkName}.part")
            runCatching {
                part.delete()
                downloadToOne(url, part, onProgress)
            }.onFailure {
                lastError = "连接失败（第 ${index + 1} 个地址）"
            }
            if (!part.isFile || part.length() < MIN_APK_BYTES) {
                part.delete()
                if (lastError.startsWith("连接失败")) lastError = "下载到的文件不完整（第 ${index + 1} 个地址）"
                continue
            }
            target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                lastError = "无法保存下载文件"
                continue
            }
            when (val verify = ApkVerify.verify(context, target, info)) {
                is ApkVerify.Result.Ok -> return@withContext Download.Success(target, verify.md5, verify.sha256)
                is ApkVerify.Result.Failed -> {
                    Log.w(TAG, "校验失败 ${url}: ${verify.reason}")
                    target.delete()
                    lastError = verify.reason
                }
            }
        }
        Download.Failed(lastError)
    }

    private fun downloadToOne(url: String, target: File, onProgress: (Int) -> Unit) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 10000
            readTimeout = 20000
            setRequestProperty("User-Agent", "sanyaoyi-android")
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) error("HTTP $code")
            val total = conn.contentLengthLong
            var read = 0L
            var lastPercent = -1
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val percent = (read * 100 / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /** 能否直接拉起安装器；不允许时返回 false，调用方引导去系统设置 */
    fun canInstall(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }.getOrDefault(true)

    fun openInstallSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { Log.w(TAG, "无法打开安装权限设置", it) }
    }

    /** 通过 FileProvider 把缓存里的 APK 交给系统安装器，不落外部存储 */
    fun install(context: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrElse {
        Log.w(TAG, "拉起安装器失败", it)
        false
    }

    /** 清掉下载目录里的历史文件（成功装上新版本后调用） */
    fun clearCache(context: Context) {
        runCatching { updateDir(context).listFiles()?.forEach { it.delete() } }
        UpdatePrefs.setPendingApk(context, null)
    }
}
