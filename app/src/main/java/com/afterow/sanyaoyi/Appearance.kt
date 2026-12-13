package com.afterow.sanyaoyi

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** 外观偏好：默认跟随系统，可在「我的」里手动切换深浅色 */
object Appearance {
    private const val PREFS = "appearance"
    private const val KEY_MODE = "night_mode"

    fun savedMode(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    fun applySaved(context: Context) {
        AppCompatDelegate.setDefaultNightMode(savedMode(context))
    }

    fun setMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MODE, mode).apply()
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun isDark(context: Context): Boolean {
        val mode = savedMode(context)
        return when (mode) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            else -> (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }
}
