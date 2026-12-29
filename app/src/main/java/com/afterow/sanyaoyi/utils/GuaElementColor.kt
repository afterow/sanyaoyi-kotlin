package com.afterow.sanyaoyi.utils

import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import androidx.annotation.ColorRes
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

/**
 * 卦符的五行上色。
 *
 * 取色口径与十二宫地支角标一致（主题里的 elementWood/Fire/Earth/Metal/Water），
 * 因此换肤与夜间模式都会自动跟随，不另存一套硬编码色。
 */
object GuaElementColor {

    /** 五行 → 主题里的元素色资源 */
    @ColorRes
    fun colorRes(element: BaguaSymbol.Element): Int = when (element) {
        BaguaSymbol.Element.METAL -> R.color.element_metal
        BaguaSymbol.Element.FIRE -> R.color.element_fire
        BaguaSymbol.Element.WOOD -> R.color.element_wood
        BaguaSymbol.Element.WATER -> R.color.element_water
        BaguaSymbol.Element.EARTH -> R.color.element_earth
    }

    /** 五行 ARGB 值 */
    fun color(element: BaguaSymbol.Element): Int = AppColors.c(colorRes(element))

    /**
     * 给一段含卦符的文本逐字上色：`☰ ☱ ☲ ☳` 里的八个符号各按自身五行着色，
     * 其它字符（卦名、空格、换行）保持原色。没有可上色的符号时原样返回。
     */
    fun paint(text: CharSequence): CharSequence {
        val plain = text.toString()
        if (plain.none { BaguaSymbol.elementOf(it) != null }) return text
        val out = SpannableString(plain)
        plain.forEachIndexed { i, ch ->
            val element = BaguaSymbol.elementOf(ch) ?: return@forEachIndexed
            out.setSpan(
                ForegroundColorSpan(color(element)), i, i + 1,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return out
    }
}
