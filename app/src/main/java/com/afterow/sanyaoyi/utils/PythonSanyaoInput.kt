package com.afterow.sanyaoyi.utils

/**
 * 三爻排盘「Python 口径对齐」工具。
 *
 * Python 参考实现（afterow/nonebot-plugin-sanyao 的 paipan.py）把三个报数的奇偶
 * 按「上→下」存进 binary：binary[0]=上爻、binary[2]=初爻；动爻索引同样是上→下，
 * 由 sum(binary)%3 得到。
 *
 * 本项目 GuaCalculator 内部约定为「下→上」（lines[0]=初爻，动爻索引 0=初爻）。
 * 本工具在入口处把 Python 口径一次转换成项目内部口径。只在报数类入口使用；
 * 手选卦象、随机起卦本身就是下→上，不需要转换。
 *
 * 【动爻口径·2026-12-20 改】按用户确认的传统梅花口径：动爻 = 三数之和 %3，
 * 余 0 当 3（自下而上第几爻）。原先对齐 Python 的「阳数个数 %3」已废弃。
 * 两者在报数 1/2 占多数时结果恰好相同（含锚点 2,1,2 与 1,1,20），
 * 但出现 3/4/7 等数时会分叉（如 1,4,7：三数和→上爻，阳数→初爻）。
 */
object PythonSanyaoInput {

    /** 三个报数 → 项目内部 lines（下→上）。 */
    fun toKotlinLines(reports: List<Int>): List<Int> {
        require(reports.size == 3) { "报数必须为三个" }
        val binaryTopDown = reports.map { if (it % 2 == 0) 0 else 1 }
        return binaryTopDown.reversed()
    }

    /**
     * 三个报数 → 项目内部动爻索引（0=初爻）。
     * 传统梅花口径：三数之和 %3，余 0 当 3，自下而上第几爻 → 0 基索引。
     * 报数均为正数，sum-1>=2，Kotlin 的 % 对正数取余行为与预期一致。
     */
    fun toKotlinMoving(reports: List<Int>): Int {
        require(reports.size == 3) { "报数必须为三个" }
        return (reports.sum() - 1) % 3
    }
}
