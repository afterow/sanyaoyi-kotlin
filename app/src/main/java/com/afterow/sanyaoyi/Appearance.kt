package com.afterow.sanyaoyi

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** 外观偏好：原版主题遵循系统/手动深浅色；其他主题使用固定风格 */
object Appearance {
    private const val PREFS = "appearance"
    private const val KEY_MODE = "night_mode"

    fun savedMode(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    fun applySaved(context: Context) {
        AppCompatDelegate.setDefaultNightMode(savedMode(context))
        AppColors.onThemeChanged(context)
    }

    fun setMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MODE, mode).apply()
        AppCompatDelegate.setDefaultNightMode(mode)
        AppColors.onThemeChanged(context)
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
