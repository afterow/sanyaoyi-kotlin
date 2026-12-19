package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 互卦算法回归测试。
 *
 * 统一口径：六爻按「变卦在下、本卦在上」拼装，上互(3/4/5爻)=互本、下互(2/3/4爻)=互变。
 * 用户报告案例：本卦坎、变卦坤，正确互卦应为「互本艮、互变坤」，
 * 旧算法（页面一给震/兑、页面二给震/坤）均为错误。
 */
class HuGuaTest {

    @Test
    fun `坎变坤 互卦为艮和坤`() {
        val ben = listOf(0, 1, 0)   // 坎
        val bian = listOf(0, 0, 0)  // 坤
        val (huBen, huBian) = huGua(ben, bian)
        assertEquals("互本应为艮", "艮", huBen.name)
        assertEquals("互变应为坤", "坤", huBian.name)
    }

    @Test
    fun `两个计算器互卦结果一致`() {
        // 三爻取奇偶 0/1 即阴阳，动中爻(索引1)
        val nums = listOf(0, 1, 0)      // 本卦坎
        val yao = listOf(1)             // 动中爻 → 变卦坤

        val page1 = GuaCalculator().toggleElement(nums, yao)
        val page2 = GuaCalculator2().calculateGua(nums, yao)

        assertEquals("本卦", page1[GuaCalculator.INDEX_MAN_GUA], page2[12])
        assertEquals("变卦", page1[GuaCalculator.INDEX_BIAN_GUA], page2[13])
        assertEquals("互本应一致且为艮", "艮", page1[GuaCalculator.INDEX_HU_BEN])
        assertEquals("互本应一致且为艮", "艮", page2[14])
        assertEquals("互变应一致且为坤", "坤", page1[GuaCalculator.INDEX_HU_BIAN])
        assertEquals("互变应一致且为坤", "坤", page2[15])
    }

    @Test
    fun `互卦必落在八卦表内`() {
        // 穷举所有本卦×变卦组合，互卦都要能在八卦表找到，不抛异常
        val all = listOf(
            listOf(1, 1, 1), listOf(1, 1, 0), listOf(1, 0, 1), listOf(1, 0, 0),
            listOf(0, 1, 1), listOf(0, 1, 0), listOf(0, 0, 1), listOf(0, 0, 0)
        )
        for (ben in all) for (bian in all) {
            val (huBen, huBian) = huGua(ben, bian)
            assertEquals(3, huBen.lines.size)
            assertEquals(3, huBian.lines.size)
        }
    }
}
