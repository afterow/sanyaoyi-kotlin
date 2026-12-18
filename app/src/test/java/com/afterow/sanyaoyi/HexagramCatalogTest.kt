package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.BAGUA_TABLE
import com.afterow.sanyaoyi.utils.HexagramCatalog
import org.junit.Assert.assertEquals
import org.junit.Test

class HexagramCatalogTest {

    @Test
    fun `六十四卦数量与卦名唯一`() {
        assertEquals(64, HexagramCatalog.all.size)
        assertEquals(64, HexagramCatalog.all.map { it.name }.toSet().size)
    }

    @Test
    fun `六爻可反查出同一卦`() {
        HexagramCatalog.all.forEach { hexagram ->
            assertEquals(hexagram.name, HexagramCatalog.find(hexagram.lines)?.name)
        }
    }

    @Test
    fun `全阳为乾卦全阴为坤卦`() {
        val qian = HexagramCatalog.find(listOf(1, 1, 1, 1, 1, 1))
        assertEquals("乾为天", qian?.name)
        assertEquals("乾", qian?.upper?.name)

        val kun = HexagramCatalog.find(listOf(0, 0, 0, 0, 0, 0))
        assertEquals("坤为地", kun?.name)
        assertEquals("坤", kun?.lower?.name)
    }

    @Test
    fun `八卦爻象与排盘引擎BAGUA_TABLE一致`() {
        // 记录详情页与排盘引擎须用同一套八卦表，否则错/综/互卦图形错乱
        BAGUA_TABLE.forEach { info ->
            val t = HexagramCatalog.trigramByName(info.name)
                ?: throw AssertionError("HexagramCatalog 缺少 ${info.name}")
            assertEquals("${info.name} 爻象须与排盘表一致", info.lines, t.bits)
        }
    }

    @Test
    fun `八卦表符合传统定式`() {
        val expected = mapOf(
            "乾" to listOf(1, 1, 1), "兑" to listOf(1, 1, 0),
            "离" to listOf(1, 0, 1), "震" to listOf(1, 0, 0),
            "巽" to listOf(0, 1, 1), "坎" to listOf(0, 1, 0),
            "艮" to listOf(0, 0, 1), "坤" to listOf(0, 0, 0)
        )
        HexagramCatalog.trigrams.forEach {
            assertEquals("${it.name} 爻象应符合传统", expected[it.name], it.bits)
        }
    }

    @Test
    fun `错卦与各爻取反一致_综卦与爻序颠倒一致`() {
        // 巽(011) 错卦→震(100)，综卦→兑(110)
        val xun = HexagramCatalog.trigramByName("巽")!!.bits
        val cuo = HexagramCatalog.trigramOf(xun.map { 1 - it })
        val zong = HexagramCatalog.trigramOf(xun.reversed())
        assertEquals("巽的错卦应为震", "震", cuo?.name)
        assertEquals("巽的综卦应为兑", "兑", zong?.name)
    }
}