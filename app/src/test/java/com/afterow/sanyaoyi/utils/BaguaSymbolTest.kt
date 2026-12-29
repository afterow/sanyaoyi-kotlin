package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 八卦符号映射：8 个卦的三爻组合、六爻重卦的上下拆分、异常输入。
 * 爻序统一「从下往上」，1 为阳。
 */
class BaguaSymbolTest {

    @Test
    fun `八个三爻卦符号`() {
        assertEquals("☰", BaguaSymbol.tri(listOf(1, 1, 1))) // 乾
        assertEquals("☱", BaguaSymbol.tri(listOf(1, 1, 0))) // 兑
        assertEquals("☲", BaguaSymbol.tri(listOf(1, 0, 1))) // 离
        assertEquals("☳", BaguaSymbol.tri(listOf(1, 0, 0))) // 震
        assertEquals("☴", BaguaSymbol.tri(listOf(0, 1, 1))) // 巽
        assertEquals("☵", BaguaSymbol.tri(listOf(0, 1, 0))) // 坎
        assertEquals("☶", BaguaSymbol.tri(listOf(0, 0, 1))) // 艮
        assertEquals("☷", BaguaSymbol.tri(listOf(0, 0, 0))) // 坤
    }

    @Test
    fun `三爻卦名`() {
        assertEquals("乾", BaguaSymbol.triName(listOf(1, 1, 1)))
        assertEquals("坎", BaguaSymbol.triName(listOf(0, 1, 0)))
        assertEquals("坤", BaguaSymbol.triName(listOf(0, 0, 0)))
    }

    @Test
    fun `六爻重卦取上卦在前下卦在后`() {
        // 水雷屯：下震（1,0,0）上坎（0,1,0）
        assertEquals("☵ ☳", BaguaSymbol.pair(listOf(1, 0, 0, 0, 1, 0)))
        // 乾为天
        assertEquals("☰ ☰", BaguaSymbol.pair(listOf(1, 1, 1, 1, 1, 1)))
        // 地天泰：下乾上坤
        assertEquals("☷ ☰", BaguaSymbol.pair(listOf(1, 1, 1, 0, 0, 0)))
        assertEquals("坤乾", BaguaSymbol.pairName(listOf(1, 1, 1, 0, 0, 0)))
    }

    @Test
    fun `只有三爻时退回单卦符号`() {
        assertEquals("☵", BaguaSymbol.pair(listOf(0, 1, 0)))
        assertEquals("坎", BaguaSymbol.pairName(listOf(0, 1, 0)))
    }

    @Test
    fun `空与不足三爻返回空串`() {
        assertEquals("", BaguaSymbol.tri(emptyList()))
        assertEquals("", BaguaSymbol.tri(listOf(1)))
        assertEquals("", BaguaSymbol.pair(emptyList()))
    }

    @Test
    fun `非一视为阴爻`() {
        // 旧数据里可能残留 2 之类，等同阴爻处理，不抛异常
        assertEquals("☷", BaguaSymbol.tri(listOf(0, 2, 0)))
    }

    @Test
    fun `装饰行是八个符号`() {
        assertEquals("☰ ☱ ☲ ☳ ☴ ☵ ☶ ☷", BaguaSymbol.ALL)
    }

    @Test
    fun `仅卦符态用两行四列`() {
        assertEquals("☰ ☱ ☲ ☳\n☴ ☵ ☶ ☷", BaguaSymbol.GRID)
    }

    @Test
    fun `八卦五行：乾兑金 离火 震巽木 坎水 艮坤土`() {
        assertEquals(BaguaSymbol.Element.METAL, BaguaSymbol.element(listOf(1, 1, 1)))  // 乾
        assertEquals(BaguaSymbol.Element.METAL, BaguaSymbol.element(listOf(1, 1, 0)))  // 兑
        assertEquals(BaguaSymbol.Element.FIRE, BaguaSymbol.element(listOf(1, 0, 1)))   // 离
        assertEquals(BaguaSymbol.Element.WOOD, BaguaSymbol.element(listOf(1, 0, 0)))   // 震
        assertEquals(BaguaSymbol.Element.WOOD, BaguaSymbol.element(listOf(0, 1, 1)))   // 巽
        assertEquals(BaguaSymbol.Element.WATER, BaguaSymbol.element(listOf(0, 1, 0)))  // 坎
        assertEquals(BaguaSymbol.Element.EARTH, BaguaSymbol.element(listOf(0, 0, 1)))  // 艮
        assertEquals(BaguaSymbol.Element.EARTH, BaguaSymbol.element(listOf(0, 0, 0)))  // 坤
        assertEquals(null, BaguaSymbol.element(listOf(1, 0)))
    }

    @Test
    fun `符号字符也能反查五行`() {
        assertEquals(BaguaSymbol.Element.METAL, BaguaSymbol.elementOf('☰'))
        assertEquals(BaguaSymbol.Element.FIRE, BaguaSymbol.elementOf('☲'))
        assertEquals(BaguaSymbol.Element.WOOD, BaguaSymbol.elementOf('☴'))
        assertEquals(BaguaSymbol.Element.WATER, BaguaSymbol.elementOf('☵'))
        assertEquals(BaguaSymbol.Element.EARTH, BaguaSymbol.elementOf('☷'))
        assertEquals(null, BaguaSymbol.elementOf('乾'))
        assertEquals(null, BaguaSymbol.elementOf(' '))
    }

    @Test
    fun `三爻记录按卦名补全成重卦符号`() {
        // 三爻记录只存三条爻，卦名却是六十四卦名，需按名补成上下两卦
        assertEquals("☵ ☳", BaguaSymbol.pairOfRecord(listOf(1, 0, 0), "水雷屯"))
        assertEquals("☰ ☰", BaguaSymbol.pairOfRecord(listOf(2, 7, 5), "乾为天"))
    }

    @Test
    fun `六爻记录直接用爻线出符号`() {
        assertEquals("☵ ☳", BaguaSymbol.pairOfRecord(listOf(1, 0, 0, 0, 1, 0), "随便"))
    }

    @Test
    fun `卦名查不到时退回空符号不崩溃`() {
        assertEquals("", BaguaSymbol.pairOfRecord(listOf(1, 0, 0), "不存在的卦"))
    }
}
