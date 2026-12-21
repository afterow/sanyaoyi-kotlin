package com.afterow.sanyaoyi

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.annotation.StyleRes
import androidx.core.content.edit

/**
 * 六套主题：原版清和 + 五套基于 taste-skill 设计引擎推导的风格主题。
 * 原版继续遵循系统/手动深浅色；其余主题为固定风格，切换后即刻生效。
 */
enum class AppTheme(
    val id: String,
    val label: String,
    val subtitle: String,
    @StyleRes val styleRes: Int,
    val dark: Boolean,
    val followsNightMode: Boolean = false
) {
    CLASSIC(
        "classic", "原版 · 清和", "中性灰白 + 系统蓝，保留原有深浅色切换",
        R.style.Theme_Sanyaoyi, dark = false, followsNightMode = true
    ),
    WARM_PAPER(
        "warm_paper", "宣纸暖棕", "和纸留白 · 赭石朱印 · 编辑式排版",
        R.style.Theme_Sanyaoyi_Warm, dark = false
    ),
    CELADON(
        "celadon", "青瓷", "青釉底色 · 草木绿强调 · 清润克制",
        R.style.Theme_Sanyaoyi_Celadon, dark = false
    ),
    VERMILION(
        "vermilion", "朱砂", "暖白宣纸 · 朱砂红 · 民俗节庆气质",
        R.style.Theme_Sanyaoyi_Vermilion, dark = false
    ),
    COSMOS(
        "cosmos", "星河", "深空蓝紫 · 星尘高光 · 夜观天象",
        R.style.Theme_Sanyaoyi_Cosmos, dark = true
    ),
    MONO(
        "mono", "墨白", "纯黑白灰 · 单一强调色 · 极简高对比",
        R.style.Theme_Sanyaoyi_Mono, dark = true
    );

    companion object {
        /** id -> 枚举，避免每次从字符串反查时遍历整张表 */
        private val byId: Map<String, AppTheme> = values().associateBy { it.id }

        fun fromId(id: String?): AppTheme = byId[id] ?: CLASSIC
    }
}

object ThemeManager {
    private const val PREFS = "appearance"
    private const val KEY_THEME = "theme_id"

    /**
     * 主题版本：每次切换主题递增。Activity 在 onActivityResumed 比对记录的版本，
     * 变化则重建自身，确保从任意页面切换主题后返回都能应用新主题（含 Fragment 视图）。
     * 用版本号而非主题 id，是因为同主题内的深浅色切换也需要页面重建。
     */
    private const val KEY_REVISION = "theme_revision"

    /** 复用同一个 SharedPreferences 实例：AppColors.c 会高频读取主题，减少重复查找 */
    @Volatile
    private var cachedPrefs: android.content.SharedPreferences? = null

    private fun prefs(context: Context): android.content.SharedPreferences =
        cachedPrefs ?: context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .also { cachedPrefs = it }

    fun current(context: Context): AppTheme =
        AppTheme.fromId(prefs(context).getString(KEY_THEME, AppTheme.CLASSIC.id))

    /** 当前主题版本，供 Activity 检测是否需要重建 */
    fun revision(context: Context): Int = prefs(context).getInt(KEY_REVISION, 0)

    fun set(context: Context, theme: AppTheme) {
        prefs(context).edit {
            putString(KEY_THEME, theme.id)
            putInt(KEY_REVISION, prefs(context).getInt(KEY_REVISION, 0) + 1)
        }
        // 全局 night mode 与新主题明暗对齐，避免 values-night 资源/直接读 uiMode 的绘制与主题配色混搭
        Appearance.applySaved(context)
    }

    /** 深浅色切换也递增版本，触发页面重建 */
    fun bumpRevision(context: Context) {
        prefs(context).edit {
            putInt(KEY_REVISION, prefs(context).getInt(KEY_REVISION, 0) + 1)
        }
    }

    /** 原版主题走 DayNight 资源限定，其余主题使用固定浅色/深色样式 */
    fun styleRes(context: Context, theme: AppTheme = current(context)): Int =
        if (theme.followsNightMode) R.style.Theme_Sanyaoyi else theme.styleRes

    /** 从任意主题样式中解析颜色属性，供主题选择卡片预览使用 */
    fun colorOf(context: Context, theme: AppTheme, attrRes: Int): Int {
        val themed = ContextThemeWrapper(context, styleRes(context, theme))
        val ta = themed.theme.obtainStyledAttributes(intArrayOf(attrRes))
        return try {
            ta.getColor(0, 0)
        } finally {
            ta.recycle()
        }
    }

    fun applySaved(context: Context) {
        AppColors.onThemeChanged(context)
    }
}
