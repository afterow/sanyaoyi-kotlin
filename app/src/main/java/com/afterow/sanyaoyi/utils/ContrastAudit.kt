package com.afterow.sanyaoyi.utils

/**
 * WCAG 2.1 相对亮度与对比度计算，供主题对比度自动审计使用。
 * 参考：https://www.w3.org/TR/WCAG21/#contrast-minimum
 */
object ContrastAudit {

    /** 计算 sRGB 颜色的相对亮度（0..1） */
    fun luminance(argb: Int): Double {
        fun channel(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** 两色对比度（1..21），1 为相同、21 为黑白 */
    fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** WCAG AA 正文最低对比度 */
    const val AA_NORMAL = 4.5
    /** WCAG AA 大字/图形最低对比度 */
    const val AA_LARGE = 3.0
}
