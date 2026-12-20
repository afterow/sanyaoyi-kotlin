package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 卦象基础数据单一来源 + 三爻排盘全量快照。
 *
 * 历史上八卦爻象与六十四卦名各存了多份，出现过「卦名对、爻图错」的漂移
 * （兑↔巽、震↔艮标反）。这里锁两件事：
 * 1. BAGUA_TABLE 必须由 HexagramCatalog.trigrams 派生，不能再各存一份；
 * 2. 64 个本卦×变卦组合的 16 位输出与 sanyao_golden.txt 完全一致。
 */
class HexagramSingleSourceTest {

    @Test
    fun `八卦表与卦名目录同源`() {
        assertEquals(8, BAGUA_TABLE.size)
        HexagramCatalog.trigrams.forEachIndexed { i, trigram ->
            val gua = BAGUA_TABLE[i]
            assertEquals("第 ${i + 1} 卦名", trigram.name, gua.name)
            assertEquals("${trigram.name} 爻象", trigram.bits, gua.lines)
            assertEquals("${trigram.name} 卦序", i + 1, gua.index)
        }
    }

    @Test
    fun `六十四卦名齐全且不重复`() {
        val names = HexagramCatalog.all.map { it.name }
        assertEquals(64, names.size)
        assertEquals("卦名不应重复", 64, names.toSet().size)
        // 抽查：上卦序号、下卦序号 → 卦名
        assertEquals("乾为天", HexagramCatalog.nameOf(1, 1))
        assertEquals("天泽履", HexagramCatalog.nameOf(1, 2))
        assertEquals("火风鼎", HexagramCatalog.nameOf(3, 5))
        assertEquals("地天泰", HexagramCatalog.nameOf(8, 1))
        assertEquals("坤为地", HexagramCatalog.nameOf(8, 8))
        // 越界返回空串，不抛异常
        assertEquals("", HexagramCatalog.nameOf(0, 1))
        assertEquals("", HexagramCatalog.nameOf(1, 9))
    }

    @Test
    fun `三爻排盘全量输出与快照一致`() {
        val golden = javaClass.classLoader!!
            .getResourceAsStream("sanyao_golden.txt")!!
            .bufferedReader(Charsets.UTF_8)
            .readText()
            .lines()
            .filter { it.isNotBlank() }

        assertEquals("快照应有 64 组", 64, golden.size)

        val calc = GuaCalculator()
        golden.forEachIndexed { row, expectedLine ->
            val key = expectedLine.substringBefore('\t')
            val expected = expectedLine.substringAfter('\t')
            val parts = key.split(',')
            val ben = parts[0].toInt()
            val bian = parts[1].toInt()
            val benLines = listOf((ben shr 2) and 1, (ben shr 1) and 1, ben and 1)
            val bianLines = listOf((bian shr 2) and 1, (bian shr 1) and 1, bian and 1)
            val changing = benLines.indices.filter { benLines[it] != bianLines[it] }
            val actual = calc.toggleElement(benLines, changing).joinToString("|")
            assertEquals("第 ${row + 1} 组（本$ben 变$bian）", expected, actual)
        }
    }
}
