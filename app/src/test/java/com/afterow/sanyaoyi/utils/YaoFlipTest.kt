package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 爻变唯一实现的回归用例。
 * 覆盖：错卦（乾坤互错、离坎互错）、变卦按动爻取反、越界不抛异常。
 */
class YaoFlipTest {

    @Test
    fun `错卦把阴阳全反`() {
        assertEquals(listOf(0, 0, 0), YaoFlip.cuo(listOf(1, 1, 1)))   // 乾 → 坤
        assertEquals(listOf(1, 1, 1), YaoFlip.cuo(listOf(0, 0, 0)))   // 坤 → 乾
        assertEquals(listOf(0, 1, 0), YaoFlip.cuo(listOf(1, 0, 1)))   // 离 → 坎
        assertEquals(listOf(1, 0, 1), YaoFlip.cuo(listOf(0, 1, 0)))   // 坎 → 离
    }

    @Test
    fun `变卦只翻动爻那一位`() {
        val ben = listOf(1, 1, 1, 1, 1, 1)                            // 乾（下→上）
        assertEquals(listOf(0, 1, 1, 1, 1, 1), YaoFlip.bianAtMovingLine(ben, 1))
        assertEquals(listOf(1, 1, 1, 1, 1, 0), YaoFlip.bianAtMovingLine(ben, 6))
        assertEquals(listOf(1, 1, 1, 0, 1, 1), YaoFlip.bianAtMovingLine(ben, 4))
    }

    @Test
    fun `动爻越界时原样返回`() {
        val ben = listOf(0, 1, 0, 1, 0, 1)
        assertEquals(ben, YaoFlip.bianAtMovingLine(ben, 0))
        assertEquals(ben, YaoFlip.bianAtMovingLine(ben, 7))
    }

    @Test
    fun `多爻同翻等价于逐个翻`() {
        val ben = listOf(1, 0, 1, 0, 1, 0)
        assertEquals(
            YaoFlip.bian(YaoFlip.bian(ben, 0), 5),
            YaoFlip.bian(ben, 0, 5)
        )
    }
}
