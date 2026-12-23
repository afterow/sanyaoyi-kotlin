package com.afterow.sanyaoyi.update

import android.content.Context
import java.io.File

/**
 * 更新相关的偏好与临时状态，全部写在应用私有 SharedPreferences 里。
 *
 * 分三类：开关（是否随启动检查、用哪个下载源）、忽略（用户说「别再提示这个版本」）、
 * 节流（上次检查、上次提示的时间戳）。
 */
object UpdatePrefs {

    private const val NAME = "update_prefs"
    private const val KEY_AUTO = "auto_check"
    private const val KEY_SOURCE = "source"
    private const val KEY_IGNORED = "ignored_version"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_LAST_PROMPT_VERSION = "last_prompt_version"
    private const val KEY_LAST_PROMPT_AT = "last_prompt_at"
    private const val KEY_PENDING_APK = "pending_apk"

    /** 同一版本的启动提醒间隔：24 小时（换版本号立即重新提醒） */
    const val PROMPT_INTERVAL_MS = 24 * 60 * 60 * 1000L

    private fun prefs(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun autoCheck(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO, true)

    fun setAutoCheck(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, value).apply()
    }

    fun source(context: Context): UpdateRepo.Source = UpdateRepo.Source.of(prefs(context).getString(KEY_SOURCE, null))

    fun setSource(context: Context, source: UpdateRepo.Source) {
        prefs(context).edit().putString(KEY_SOURCE, source.key).apply()
    }

    /** 点「忽略此版本」后，该版本不再自动提示；装上新版本后自动失效 */
    fun ignoredVersion(context: Context): String? = prefs(context).getString(KEY_IGNORED, null)

    fun ignore(context: Context, version: String) {
        prefs(context).edit().putString(KEY_IGNORED, Versions.normalize(version)).apply()
    }

    fun lastCheckAt(context: Context): Long = prefs(context).getLong(KEY_LAST_CHECK, 0L)

    fun markChecked(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    /** 只有「自动检查」开关能拦住启动检查；不做时间窗节流，每次冷启动都可以查 */
    fun canAutoCheckNow(context: Context): Boolean = autoCheck(context)

    /** 同一版本 24 小时内只提醒一次；换了新版本号就重新提醒 */
    fun shouldPrompt(context: Context, version: String): Boolean {
        val v = Versions.normalize(version)
        if (ignoredVersion(context) == v) return false
        val p = prefs(context)
        if (p.getString(KEY_LAST_PROMPT_VERSION, null) != v) return true
        return System.currentTimeMillis() - p.getLong(KEY_LAST_PROMPT_AT, 0L) >= PROMPT_INTERVAL_MS
    }

    fun markPrompted(context: Context, version: String) {
        prefs(context).edit()
            .putString(KEY_LAST_PROMPT_VERSION, Versions.normalize(version))
            .putLong(KEY_LAST_PROMPT_AT, System.currentTimeMillis())
            .apply()
    }

    /** 已经下载并通过校验、只等用户去系统设置里放开「安装未知应用」的 APK */
    fun pendingApk(context: Context): File? =
        prefs(context).getString(KEY_PENDING_APK, null)?.let { File(it) }?.takeIf { it.isFile }

    fun setPendingApk(context: Context, file: File?) {
        prefs(context).edit().apply {
            if (file == null) remove(KEY_PENDING_APK) else putString(KEY_PENDING_APK, file.absolutePath)
        }.apply()
    }
}
