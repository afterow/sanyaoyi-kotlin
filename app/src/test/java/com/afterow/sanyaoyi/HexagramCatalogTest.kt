package com.afterow.sanyaoyi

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
}