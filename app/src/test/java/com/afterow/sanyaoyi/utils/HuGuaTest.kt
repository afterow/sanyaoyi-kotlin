package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun `单一计算器 坎变坤 四卦与十二宫齐全`() {
        // 三爻取奇偶 0/1 即阴阳，动中爻(索引1)
        val nums = listOf(0, 1, 0)      // 本卦坎
        val yao = listOf(1)             // 动中爻 → 变卦坤

        val result = GuaCalculator().toggleElement(nums, yao)

        assertEquals("结果长度", GuaCalculator.RESULT_SIZE, result.size)
        assertEquals("本卦", "坎", result[GuaCalculator.INDEX_MAN_GUA])
        assertEquals("变卦", "坤", result[GuaCalculator.INDEX_BIAN_GUA])
        assertEquals("互本应为艮", "艮", result[GuaCalculator.INDEX_HU_BEN])
        assertEquals("互变应为坤", "坤", result[GuaCalculator.INDEX_HU_BIAN])
        // 十二宫每格都应有卦名（合并两套实现后不再有第二份输出可对照，这里守住非空）
        result.take(12).forEachIndexed { index, name ->
            assertTrue("第 $index 宫不应为空", name.isNotBlank())
        }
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
