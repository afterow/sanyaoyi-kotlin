package com.afterow.sanyaoyi.utils

/**
 * 爻变（错卦 / 变卦）的唯一实现。
 *
 * 约定：入参与返回值都是「下→上」的 0/1 爻位（1=阳、0=阴），与 [GuaInfo.lines] 一致。
 * 需要「上→下」显示时用 [Palace.linesTopFirst] 这类转换，不要在这里顺手反转，
 * 否则同一条爻会在不同页面朝不同方向翻，历史上的「兑卦显示反了」就是这么来的。
 */
object YaoFlip {

    /** 错卦：阴阳全反，三爻、六爻通用。 */
    fun cuo(lines: List<Int>): List<Int> = lines.map { 1 - it }

    /** 变卦：把 [positions]（0 起、下→上）列出的爻位逐个取反，越界忽略。 */
    fun bian(lines: List<Int>, vararg positions: Int): List<Int> {
        val out = lines.toMutableList()
        positions.forEach { if (it in out.indices) out[it] = 1 - out[it] }
        return out
    }

    /**
     * 变卦：按动爻序号（1 起，1=最下爻）取反一次。
     * 序号越界时原样返回，调用方不必再自己判边界。
     */
    fun bianAtMovingLine(lines: List<Int>, moving: Int): List<Int> =
        if (moving in 1..lines.size) bian(lines, moving - 1) else lines.toList()
}
