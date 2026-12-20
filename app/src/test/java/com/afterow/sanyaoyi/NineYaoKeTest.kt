package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.NineYaoCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 九爻克关系：书中例一的「运、利克权」「产、势克威」两条批注必须由环位算出，不查表 */
class NineYaoKeTest {

    @Test
    fun `书中例一批注与算法一致`() {
        assertEquals(listOf("运", "利"), NineYaoCalculator.keBy(9)) // 权
        assertEquals(listOf("产", "势"), NineYaoCalculator.keBy(8)) // 威
    }

    @Test
    fun `中宫主爻不受克`() {
        assertTrue(NineYaoCalculator.keBy(5).isEmpty())
    }

    @Test
    fun `外圈八位各被两位所克且互为相邻`() {
        val outer = listOf(1, 2, 3, 4, 6, 7, 8, 9)
        outer.forEach { n ->
            val ke = NineYaoCalculator.keBy(n)
            assertEquals("位$n 应被两位所克", 2, ke.size)
            // 克是相邻关系：被克的两位也把本位列为克者之一
            ke.forEach { name ->
                val num = mapOf(
                    "产" to 1, "运" to 2, "势" to 3, "利" to 4,
                    "功" to 6, "时" to 7, "威" to 8, "权" to 9
                ).getValue(name)
                assertTrue(
                    "位$num 的克者应含位$n",
                    NineYaoCalculator.keBy(num).contains(
                        mapOf(
                            1 to "产", 2 to "运", 3 to "势", 4 to "利",
                            6 to "功", 7 to "时", 8 to "威", 9 to "权"
                        ).getValue(n)
                    )
                )
            }
        }
    }

    @Test
    fun `书中例一艮乾坎只有权威为顺爻且各被两位所克`() {
        // 例一「艮乾坎」＝ 先天序 7、1、6；书中批「得权」「得威」，其余逆
        val chart = NineYaoCalculator.chart(listOf(7, 1, 6))!!
        // 主爻在书里写「刚·动」，不算顺爻，故排除
        val shun = chart.positions.filter { it.favorable && !it.master }.map { it.meaning }
        assertEquals(listOf("威", "权"), shun.sortedBy { it })
        assertEquals("运、利", chart.positions[8].keText())
        assertEquals("产、势", chart.positions[7].keText())
    }
}
