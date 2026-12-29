package com.afterow.sanyaoyi.data

import android.content.Context

/**
 * 卦名显示形态：文字 / 文字 + 卦符 / 仅卦符。
 *
 * 影响到首页标题区（「三爻易」与八卦行）、历史页「往年今日」的卦名，以及排盘演示十二宫中央四卦；
 * 首页标题区点击即可循环切换，也在「外观与排盘」里提供同一入口。
 */
object GuaGlyphPrefs {

    private const val PREFS = "gua_glyph"
    private const val KEY_MODE = "mode"
    private const val KEY_ELEMENT_COLOR = "element_color"

    /** 只显示文字（旧观感） */
    const val MODE_TEXT = 0

    /** 文字 + 卦符（默认：标题下方带一行八卦，卦名旁带上卦下卦符号） */
    const val MODE_TEXT_SYMBOL = 1

    /** 只显示卦符（「三爻」以卦的形式出现） */
    const val MODE_SYMBOL = 2

    fun mode(context: Context): Int {
        val value = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MODE, MODE_TEXT_SYMBOL)
        return if (value in MODE_TEXT..MODE_SYMBOL) value else MODE_TEXT_SYMBOL
    }

    fun setMode(context: Context, mode: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MODE, mode.coerceIn(MODE_TEXT, MODE_SYMBOL)).apply()
    }

    /** 循环切换：文字 + 卦符 → 仅卦符 → 文字 → 文字 + 卦符 */
    fun next(mode: Int): Int = when (mode) {
        MODE_TEXT_SYMBOL -> MODE_SYMBOL
        MODE_SYMBOL -> MODE_TEXT
        else -> MODE_TEXT_SYMBOL
    }

    /** 设置页与提示文案 */
    fun label(mode: Int): String = when (mode) {
        MODE_TEXT -> "文字"
        MODE_SYMBOL -> "卦符"
        else -> "文字 + 卦符"
    }

    /**
     * 卦符是否按五行上色：乾兑金、离火、震巽木、坎水、艮坤土。
     *
     * 默认开启；关掉后一律用正文墨色，与旧观感一致。
     */
    fun elementColorEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ELEMENT_COLOR, true)

    fun setElementColorEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ELEMENT_COLOR, enabled).apply()
    }
}
