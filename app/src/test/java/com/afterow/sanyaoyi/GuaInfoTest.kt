package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.BAGUA_TABLE
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.findGua
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 八卦爻象表正确性回归测试。
 *
 * 传统八卦（下→上，阳1阴0）：
 * 乾三连111、兑上缺110、离中虚101、震仰盂100、
 * 巽下断011、坎中满010、艮覆碗001、坤六断000。
 * 曾出现兑↔巽、震↔艮两两标反的 bug（坎动上爻错显示为兑），此处锁定正确值。
 */
class GuaInfoTest {

    @Test
    fun baguaLinesMatchTradition() {
        val expected = mapOf(
            "乾" to listOf(1, 1, 1),
            "兑" to listOf(1, 1, 0),
            "离" to listOf(1, 0, 1),
            "震" to listOf(1, 0, 0),
            "巽" to listOf(0, 1, 1),
            "坎" to listOf(0, 1, 0),
            "艮" to listOf(0, 0, 1),
            "坤" to listOf(0, 0, 0)
        )
        assertEquals("八卦表应恰为八卦", 8, BAGUA_TABLE.size)
        BAGUA_TABLE.forEach { info ->
            assertEquals("${info.name} 爻象应符合传统", expected[info.name], info.lines)
        }
    }

    @Test
    fun findGuaByTraditionalLines() {
        assertEquals("兑", findGua(listOf(1, 1, 0))?.name)
        assertEquals("巽", findGua(listOf(0, 1, 1))?.name)
        assertEquals("震", findGua(listOf(1, 0, 0))?.name)
        assertEquals("艮", findGua(listOf(0, 0, 1))?.name)
    }

    @Test
    fun kanMovingTopLineBecomesXun() {
        // 用户报告案例：坎(阴阳阴)动上爻 → 巽(阴阴阳)
        val result = GuaCalculator().toggleElement(listOf(0, 1, 0), listOf(2))
        assertEquals(GuaCalculator.RESULT_SIZE, result.size)
        assertEquals("本卦应为坎", "坎", result[GuaCalculator.INDEX_MAN_GUA])
        assertEquals("坎动上爻应变巽", "巽", result[GuaCalculator.INDEX_BIAN_GUA])
    }

    @Test
    fun duiMovingTopLineBecomesQian() {
        // 兑(阳阳阴)动上爻 → 乾(阳阳阳)
        val result = GuaCalculator().toggleElement(listOf(1, 1, 0), listOf(2))
        assertEquals("本卦应为兑", "兑", result[GuaCalculator.INDEX_MAN_GUA])
        assertEquals("兑动上爻应变乾", "乾", result[GuaCalculator.INDEX_BIAN_GUA])
    }
}
