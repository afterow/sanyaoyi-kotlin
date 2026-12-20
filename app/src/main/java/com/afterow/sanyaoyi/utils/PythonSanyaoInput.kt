package com.afterow.sanyaoyi.utils

/**
 * 三爻排盘「Python 口径对齐」工具。
 *
 * Python 参考实现（afterow/nonebot-plugin-sanyao 的 paipan.py）把三个报数的奇偶
 * 按「上→下」存进 binary：binary[0]=上爻、binary[2]=初爻；动爻索引同样是上→下，
 * 由 sum(binary)%3 得到。
 *
 * 本项目 GuaCalculator 内部约定为「下→上」（lines[0]=初爻，动爻索引 0=初爻）。
 * 本工具在入口处把 Python 口径一次转换成项目内部口径，使排盘结果（本/变/互/宫）
 * 与 Python 逐项一致。只在报数类入口使用；手选卦象、随机起卦本身就是下→上，
 * 不需要转换。
 */
object PythonSanyaoInput {

    /** 三个报数 → 项目内部 lines（下→上）。 */
    fun toKotlinLines(reports: List<Int>): List<Int> {
        require(reports.size == 3) { "报数必须为三个" }
        val binaryTopDown = reports.map { if (it % 2 == 0) 0 else 1 }
        return binaryTopDown.reversed()
    }

    /** 三个报数 → 项目内部动爻索引（0=初爻）。 */
    fun toKotlinMoving(reports: List<Int>): Int {
        require(reports.size == 3) { "报数必须为三个" }
        val binaryTopDown = reports.map { if (it % 2 == 0) 0 else 1 }
        val pythonIndex = binaryTopDown.sum() % 3 // 上→下：0=上爻、2=初爻
        return 2 - pythonIndex                     // 下→上：0=初爻、2=上爻
    }
}
