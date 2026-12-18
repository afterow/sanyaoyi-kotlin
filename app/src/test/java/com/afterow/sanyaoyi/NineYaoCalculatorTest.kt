package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.NineYaoCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 九爻排盘回归测试。断言值全部取自《三才八阵指迷录补注》第五章解卦数例，
 * 逐爻核对洛书象、顺逆与主爻化解，确保算法与古法一致。
 */
class NineYaoCalculatorTest {

    private fun results(codes: List<Int>): List<String> {
        val chart = NineYaoCalculator.chart(codes)!!
        return chart.positions.map { it.resultText() }
    }

    @Test
    fun `报数归一遵循文档规则`() {
        // 123 → 乾兑离；678 → 坎艮坤；9→1，0→2（以0当10）
        assertEquals(listOf(1, 2, 3), listOf(1, 2, 3).map(NineYaoCalculator::fromReport))
        assertEquals(listOf(6, 7, 8), listOf(6, 7, 8).map(NineYaoCalculator::fromReport))
        assertEquals(1, NineYaoCalculator.fromReport(9))
        assertEquals(2, NineYaoCalculator.fromReport(0))
        assertEquals(2, NineYaoCalculator.fromReport(10))
    }

    @Test
    fun `三才数取余定卦整除为坤`() {
        assertEquals(1, NineYaoCalculator.fromThreeTalent(1))
        assertEquals(4, NineYaoCalculator.fromThreeTalent(4))
        assertEquals(8, NineYaoCalculator.fromThreeTalent(8)) // 8 % 8 == 0 → 坤
        assertEquals(7, NineYaoCalculator.fromThreeTalent(15)) // 15 % 8 == 7 → 艮
    }

    @Test
    fun `报数735起艮离巽卦`() {
        val chart = NineYaoCalculator.fromReports(listOf(7, 3, 5))!!
        assertEquals("艮", chart.upper.name)
        assertEquals("离", chart.middle.name)
        assertEquals("巽", chart.lower.name)
        assertEquals("735", chart.code)
        // 文档下编：卦号首位=上卦先天序，7xx 属山门阵(711-788)；艮(7)即山
        assertEquals("山门阵", chart.arrayName)
    }

    @Test
    fun `例一艮乾坎逐爻顺逆与化解`() {
        // 书中：一四七爻皆逆；仅权(9)与威(8)为顺；主爻为阳刚而动，
        // 时(7)、势(3)、产(1)三逆爻被化解。
        val r = results(listOf(7, 1, 6))
        assertEquals("失产 可化", r[0]) // 地一
        assertEquals("失运", r[1])      // 风二
        assertEquals("失势 可化", r[2]) // 火三
        assertEquals("失利", r[3])      // 泽四
        assertEquals("刚·动", r[4])     // 人五 主爻阳
        assertEquals("失功", r[5])      // 山六
        assertEquals("失时 可化", r[6]) // 水七
        assertEquals("得威", r[7])      // 雷八 阴符居阴位为顺
        assertEquals("得权", r[8])      // 天九 阳符居阳位为顺
    }

    @Test
    fun `例二坤兑坤主爻阳化解权势时产`() {
        // 书中：主爻为阳，权(9)、势(3)、时(7)、产(1)四爻化为无害。
        val r = results(listOf(8, 2, 8))
        assertEquals("失产 可化", r[0])
        assertEquals("失势 可化", r[2])
        assertEquals("刚·动", r[4])
        assertEquals("失时 可化", r[6])
        assertEquals("失权 可化", r[8])
    }

    @Test
    fun `例三艮离巽主爻阴化解运功利`() {
        // 书中：权势威顺；主爻为阴，运(2)、功(6)、利(4)三爻化。
        val r = results(listOf(7, 3, 5))
        assertEquals("失产", r[0])      // 地一 逆，阴主不化阴性逆爻
        assertEquals("失运 可化", r[1]) // 风二
        assertEquals("得势", r[2])      // 火三
        assertEquals("失利 可化", r[3]) // 泽四
        assertEquals("柔·和", r[4])     // 人五 主爻阴
        assertEquals("失功 可化", r[5]) // 山六
        assertEquals("失时", r[6])      // 水七
        assertEquals("得威", r[7])      // 雷八
        assertEquals("得权", r[8])      // 天九
    }

    @Test
    fun `例四坤离乾主爻阴化解运功利`() {
        // 书中：权(9)、时(7)、运(2)、功(6)、利(4)皆逆；主爻为阴主和气，运功利益化。
        val r = results(listOf(8, 3, 1))
        assertEquals("得产", r[0])      // 地一 阳符居阳位顺
        assertEquals("失运 可化", r[1])
        assertEquals("得势", r[2])
        assertEquals("失利 可化", r[3])
        assertEquals("柔·和", r[4])
        assertEquals("失功 可化", r[5])
        assertEquals("失时", r[6])
        assertEquals("得威", r[7])
        assertEquals("失权", r[8])
    }

    @Test
    fun `九位象与洛书数一一对应`() {
        val chart = NineYaoCalculator.chart(listOf(1, 1, 1))!!
        assertEquals(9, chart.positions.size)
        val expected = listOf("地", "风", "火", "泽", "人", "山", "水", "雷", "天")
        assertEquals(expected, chart.positions.map { it.image })
        assertEquals((1..9).toList(), chart.positions.map { it.number })
        // 阳位奇数、阴位偶数
        chart.positions.forEach { assertEquals(it.number % 2 == 1, it.yangPosition) }
    }

    @Test
    fun `非法卦序返回空`() {
        assertNull(NineYaoCalculator.chart(emptyList()))
        assertNull(NineYaoCalculator.chart(listOf(0, 1, 2)))
        assertNull(NineYaoCalculator.chart(listOf(1, 2, 9)))
        assertNotNull(NineYaoCalculator.chart(listOf(1, 1, 1)))
    }

    @Test
    fun `顺逆与位阴阳一致性抽查`() {
        val chart = NineYaoCalculator.chart(listOf(1, 2, 3))!!
        chart.positions.filter { !it.master }.forEach {
            val expected = (it.line == 1 && it.yangPosition) || (it.line == 0 && !it.yangPosition)
            assertEquals("位${it.number}顺逆判断", expected, it.favorable)
        }
        // 主爻不参与顺逆文案，被化解的逆爻不会是顺爻
        assertFalse(chart.positions.any { it.resolved && it.favorable })
    }

    @Test
    fun `盘面使用书中同款符号`() {
        // 顺○、逆╳、可化⊕、主爻阳动阴静（与 APK StringFog 解出的符号一致）
        val chart = NineYaoCalculator.chart(listOf(7, 1, 6))!!
        assertEquals("○", NineYaoCalculator.SYMBOL_SHUN)
        assertEquals("╳", NineYaoCalculator.SYMBOL_NI)
        assertEquals("⊕", NineYaoCalculator.SYMBOL_HUA)
        // 例一：位一可化⊕、位八顺○、主爻阳动
        assertEquals("⊕", chart.positions[0].symbolText())
        assertEquals("○", chart.positions[7].symbolText())
        assertEquals("动", chart.positions[4].symbolText())
        // 阴主爻显示「静」
        val chart2 = NineYaoCalculator.chart(listOf(7, 3, 5))!!
        assertEquals("静", chart2.positions[4].symbolText())
    }

    @Test
    fun `断语由九爻状态实时计算得出`() {
        // 735 艮离巽：天地争一有成有破、山泽化一无害、财运多逆(0个顺)、官运多顺(2个顺)
        val r = NineYaoCalculator.chart(listOf(7, 3, 5))!!.readings().associate { it.key to it.text }
        assertEquals(7, r.size)
        assertEquals("争一有成有破", r["天地"])
        assertEquals("化一无害", r["山泽"])
        assertEquals("平一逢凶化吉", r["风雷"])
        assertEquals("争一有利有害", r["水火"])
        // 不依赖静态表：换一卦断语必须随之改变
        val r2 = NineYaoCalculator.chart(listOf(1, 1, 1))!!.readings().associate { it.key to it.text }
        assertEquals("合一诸事易成", r2["天地"])
        // 乾乾乾：位1、7阳符居阳位为顺，位4阳符居阴位为逆 → 顺顺逆 = 多顺
        assertEquals("多顺", r2["财运"])
    }

}
