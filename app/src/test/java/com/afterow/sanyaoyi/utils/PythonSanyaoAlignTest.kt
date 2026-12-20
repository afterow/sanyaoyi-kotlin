package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 三爻排盘基准例子。
 *
 * 2026-12-20 起动爻口径改为「三数之和 %3，余0当3」（传统梅花），
 * 不再对齐 Python paipan.py 的「阳数个数 %3」。
 * 本组 10 个基准 case 的报数多为 1/2（或 3/5/20 恰好同余），
 * 两套口径在本组上结果相同，故期望值保持不变，仍作为回归基准。
 *
 * 区分两套口径的反例见 [三数和口径与Python阳数口径在报数147上分叉]：
 * 报数 1,4,7 三数和→上爻(震)，Python 阳数→初爻(艮)。
 *
 * 期望值原始出处：afterow/nonebot-plugin-sanyao 的
 * nonebot_plugin_sanyao/util/paipan.py::calculate_element_changes。
 */
class PythonSanyaoAlignTest {

    private data class Case(
        val reports: List<Int>,
        val ben: String,
        val bian: String,
        val huBen: String,
        val huBian: String
    )

    private val cases = listOf(
        Case(listOf(2, 1, 2), "坎", "坤", "艮", "坤"),   // 锚点：坎变坤、互艮变坤
        Case(listOf(1, 2, 2), "艮", "巽", "震", "兑"),
        Case(listOf(2, 2, 1), "震", "兑", "坎", "离"),
        Case(listOf(1, 1, 1), "乾", "兑", "巽", "离"),
        Case(listOf(2, 2, 2), "坤", "艮", "震", "坎"),
        Case(listOf(2, 1, 1), "兑", "坎", "巽", "离"),
        Case(listOf(1, 2, 1), "离", "艮", "兑", "巽"),
        Case(listOf(1, 1, 2), "巽", "乾", "离", "兑"),
        Case(listOf(1, 1, 20), "巽", "乾", "离", "兑"),
        Case(listOf(3, 5, 2), "巽", "乾", "离", "兑")
    )

    @Test
    fun `报数三爻排盘逐项对齐Python基准`() {
        cases.forEach { c ->
            val lines = PythonSanyaoInput.toKotlinLines(c.reports)
            val moving = PythonSanyaoInput.toKotlinMoving(c.reports)
            val r = GuaCalculator().toggleElement(lines, listOf(moving))
            assertEquals("${c.reports} 本卦", c.ben, r[GuaCalculator.INDEX_MAN_GUA])
            assertEquals("${c.reports} 变卦", c.bian, r[GuaCalculator.INDEX_BIAN_GUA])
            assertEquals("${c.reports} 互本", c.huBen, r[GuaCalculator.INDEX_HU_BEN])
            assertEquals("${c.reports} 互变", c.huBian, r[GuaCalculator.INDEX_HU_BIAN])
        }
    }

    @Test
    fun `艮卦报数122不再显示震`() {
        // Python：报数 1,2,2 → binary(上→下)=[1,0,0]=艮；Kotlin 转换后应为下→上 [0,0,1]
        assertEquals(listOf(0, 0, 1), PythonSanyaoInput.toKotlinLines(listOf(1, 2, 2)))
        val r = GuaCalculator().toggleElement(
            PythonSanyaoInput.toKotlinLines(listOf(1, 2, 2)),
            listOf(PythonSanyaoInput.toKotlinMoving(listOf(1, 2, 2)))
        )
        assertEquals("艮", r[GuaCalculator.INDEX_MAN_GUA])
    }

    @Test
    fun `三数和口径与Python阳数口径在报数147上分叉`() {
        // 1,4,7：和=12 → (12-1)%3=2 → 上爻(idx2)动 → 本离变震、互坎/艮。
        // 若退回 Python 阳数口径：偶偶奇 → 阳数1 → pythonIdx=1 → 下→上idx0 初爻动 → 艮。
        // 此例专用于锁定「三数之和」口径，防止误改回阳数口径。
        assertEquals(2, PythonSanyaoInput.toKotlinMoving(listOf(1, 4, 7)))
        val r = GuaCalculator().toggleElement(
            PythonSanyaoInput.toKotlinLines(listOf(1, 4, 7)),
            listOf(PythonSanyaoInput.toKotlinMoving(listOf(1, 4, 7)))
        )
        assertEquals("离", r[GuaCalculator.INDEX_MAN_GUA])
        assertEquals("震", r[GuaCalculator.INDEX_BIAN_GUA])
        assertEquals("坎", r[GuaCalculator.INDEX_HU_BEN])
        assertEquals("艮", r[GuaCalculator.INDEX_HU_BIAN])
    }
}
