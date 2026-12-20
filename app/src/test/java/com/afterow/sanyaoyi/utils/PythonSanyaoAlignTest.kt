package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 三爻排盘对齐 Python paipan.py 的基准例子。
 *
 * 期望值来自 Python 真实输出（afterow/nonebot-plugin-sanyao 的
 * nonebot_plugin_sanyao/util/paipan.py::calculate_element_changes），
 * 断言 Kotlin 经 PythonSanyaoInput 转换后，本/变/互本/互变逐项一致。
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
}
