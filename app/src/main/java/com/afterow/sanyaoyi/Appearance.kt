package com.afterow.sanyaoyi

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit

/**
 * 外观偏好：原版主题遵循系统/手动深浅色；其余五套为固定明暗风格。
 *
 * 明暗只认一个来源 [effectiveMode]：固定主题按其自带明暗强制对齐全局 night mode，
 * 原版主题才走用户保存的深浅偏好。这样 values-night 资源、直接读 uiMode 的绘制
 * （BaziUiRenderer / NatalChartView）与主题 attr 三者始终一致，不会浅色主题配深色绘制。
 */
object Appearance {
    private const val PREFS = "appearance"
    private const val KEY_MODE = "night_mode"

    fun savedMode(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    /**
     * 当前主题真正应采用的 night mode：固定主题按其明暗强制对齐，原版主题走用户偏好。
     * 这是全局 night mode 与所有明暗判断的唯一来源。
     */
    fun effectiveMode(context: Context): Int {
        val theme = ThemeManager.current(context)
        if (!theme.followsNightMode) {
            return if (theme.dark) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        }
        return savedMode(context)
    }

    fun applySaved(context: Context) {
        AppCompatDelegate.setDefaultNightMode(effectiveMode(context))
        AppColors.onThemeChanged(context)
    }

    /**
     * ☀/☾ 深浅开关。原版主题直接应用目标深浅；固定主题自身明暗不可变，
     * 此时先切回原版主题再应用，保证开关「点了就变」且不与主题风格打架。
     */
    fun setMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit {
                putInt(KEY_MODE, mode)
            }
        if (!ThemeManager.current(context).followsNightMode) {
            // 固定主题 -> 回原版；ThemeManager.set 内部会 applySaved 对齐 mode 并重建页面
            ThemeManager.set(context, AppTheme.CLASSIC)
            return
        }
        applySaved(context)
        ThemeManager.bumpRevision(context)
    }

    fun isDark(context: Context): Boolean {
        val theme = ThemeManager.current(context)
        if (!theme.followsNightMode) return theme.dark
        return when (savedMode(context)) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            else -> (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }
}
