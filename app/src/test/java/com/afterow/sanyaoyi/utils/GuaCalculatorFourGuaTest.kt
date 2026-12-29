package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * [GuaCalculator.fourGua] 与 [GuaCalculator.toggleElement] 必须同口径：
 * 四卦名与结果数组 12–15 位一一对应，爻线能满足三爻成卦。
 */
class GuaCalculatorFourGuaTest {

    private val cases = listOf(
        Triple(listOf(1, 0, 1), listOf(1), "中爻动"),
        Triple(listOf(7, 8, 9), listOf(0, 2), "初、三爻动"),
        Triple(listOf(1, 1, 1), listOf<Int>(), "纯阳不动"),
        Triple(listOf(2, 4, 6), listOf(0), "纯阴动初爻")
    )

    @Test
    fun `四卦与结果数组同名`() {
        cases.forEach { (lines, moving, label) ->
            val result = GuaCalculator().toggleElement(lines, moving)
            val four = GuaCalculator().fourGua(lines, moving)
            assertNotNull("$label：四卦不应为空", four)
            four!!
            assertEquals("$label 本卦", result[GuaCalculator.INDEX_MAN_GUA], four[0].name)
            assertEquals("$label 变卦", result[GuaCalculator.INDEX_BIAN_GUA], four[1].name)
            assertEquals("$label 互本", result[GuaCalculator.INDEX_HU_BEN], four[2].name)
            assertEquals("$label 互变", result[GuaCalculator.INDEX_HU_BIAN], four[3].name)
        }
    }

    @Test
    fun `四卦各为三爻且可出卦符`() {
        cases.forEach { (lines, moving, label) ->
            val four = GuaCalculator().fourGua(lines, moving)!!
            four.forEach { gua ->
                assertEquals("$label：应为三爻单卦", 3, gua.lines.size)
                assertEquals("$label：卦符不该为空", true, BaguaSymbol.tri(gua.lines).isNotEmpty())
            }
        }
    }

    @Test
    fun `爻数不足时返回空`() {
        assertEquals(null, GuaCalculator().fourGua(listOf(1, 0), listOf(0)))
    }
}
