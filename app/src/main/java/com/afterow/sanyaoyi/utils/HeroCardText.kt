package com.afterow.sanyaoyi.utils

import android.util.TypedValue
import android.widget.TextView

/**
 * 页头卡（排盘页节气卡、首页四柱卡）的字号钳制。
 *
 * 这两块卡面是按设计稿排的固定构图：左边时间与日期、右边两行四柱，
 * 卡高固定（150dp / 224dp）、不能随字号撑开。系统字号调到 1.5～2.0 倍时，
 * sp 直接乘以 fontScale 会把日期顶到四柱上，所以卡面文字按
 * 「设计字号 × min(字体缩放, [MAX_SCALE])」折算成像素再设回去，
 * 最多只放大 [MAX_SCALE] 倍；配合布局里的单行省略，字再大也只是日期缩短，
 * 不会压到右侧四柱。页面其它地方仍然完整跟随系统字号。
 */
object HeroCardText {

    /** 卡面文字允许的最大放大倍数 */
    const val MAX_SCALE = 1.15f

    /** 允许的最小缩放：系统把字调小时不跟着缩到看不清 */
    const val MIN_SCALE = 0.9f

    /**
     * 实际生效的缩放倍数。[fontScale] 取系统设置，钳在 [MIN_SCALE]～[MAX_SCALE] 之间。
     * 抽成纯函数便于单测：字号再大也不会超过 [MAX_SCALE] 倍。
     */
    fun scale(fontScale: Float): Float = fontScale.coerceIn(MIN_SCALE, MAX_SCALE)

    /**
     * 按设计字号 [designSp] 设置 [view] 的字号，忽略系统 fontScale 的无限放大。
     * 用 PX 设置而非 SP：SP 会再次乘上 fontScale，这里已经手工折算过。
     */
    fun cap(view: TextView, designSp: Float) {
        val metrics = view.resources.displayMetrics
        val effective = designSp * scale(view.resources.configuration.fontScale)
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, effective * metrics.density)
    }
}
