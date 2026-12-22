package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.ShenSha
import com.tyme.eightchar.EightChar
import com.tyme.solar.SolarTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** 八字核心口径的回归测试：四柱、神煞、小运、流日 */
class BaziCalcTest {

    private fun chart(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): EightChar =
        SolarTime.fromYmdHms(year, month, day, hour, minute, 0).lunarHour.eightChar

    @Test
    fun `四柱与节气边界正确`() {
        val eightChar = chart(2026, 12, 12, 12, 27)
        assertEquals("丙午", eightChar.year.name)
        assertEquals("庚子", eightChar.month.name)
        assertEquals("庚申", eightChar.day.name)
        assertEquals("壬午", eightChar.hour.name)
    }

    @Test
    fun `神煞与问真同口径`() {
        val eightChar = chart(2026, 12, 12, 12, 27)
        // 与问真页面对齐的四柱神煞（顺序也一致）
        val expected = listOf(
            listOf("福星贵人", "德秀贵人", "血刃"),
            listOf("福星贵人", "空亡", "灾煞", "将星"),
            listOf("文昌贵人", "八专日", "天德合", "禄神", "驿马", "孤辰", "丧门", "学堂"),
            listOf("福星贵人", "月德贵人", "德秀贵人", "将星", "血刃")
        )
        val full = ShenSha.calculate(eightChar)
        assertEquals(expected, full.map { col -> col.filter { it !in ShenSha.EXTRA_NAMES } })
        // 补判 19 项在问真结果上按公式叠加：此盘丙年庚子月庚申日壬午时
        val extras = full.map { col -> col.filter { it in ShenSha.EXTRA_NAMES } }
        assertEquals(
            listOf(
                listOf("天福贵人", "月空"),
                listOf("天福贵人"),
                listOf("暗禄", "雷霆煞"),
                listOf("天福贵人", "截路空亡")
            ),
            extras
        )
        assertEquals("贵人", ShenSha.categoryOf("天乙贵人"))
        assertEquals("刑煞", ShenSha.categoryOf("九丑日"))
        assertEquals("吉神", ShenSha.kindOf("天乙贵人"))
    }

    @Test
    fun `小运自时柱顺行`() {
        val eightChar = chart(2026, 12, 12, 12, 27)
        // 阳年男命顺行：1 岁壬午，2 岁癸未，3 岁甲申
        val first = eightChar.hour
        assertEquals("壬午", first.name)
        assertEquals("癸未", first.next(1).name)
        assertEquals("甲申", first.next(2).name)
    }

    @Test
    fun `流日干支正确`() {
        val day = com.tyme.sixtycycle.SixtyCycleDay.fromSolarDay(
            com.tyme.solar.SolarDay.fromYmd(2035, 2, 4)
        )
        assertEquals("丙申", day.sixtyCycle.name)
    }

    @Test
    fun `真太阳时按经度西移`() {
        val offset = com.afterow.sanyaoyi.utils.SolarCorrection.offsetMinutes(
            LocalDateTime.of(2026, 12, 12, 12, 27), 113.06
        )
        assertTrue(offset < 0)
        assertTrue(offset > -60)
    }

    @Test
    fun `十神以日主为准`() {
        val eightChar = chart(2026, 12, 12, 12, 27)
        val dayStem = eightChar.day.heavenStem // 庚
        // 年干丙、时干壬，均以日主庚为我
        assertEquals("七杀", dayStem.getTenStar(eightChar.year.heavenStem).name)
        assertEquals("食神", dayStem.getTenStar(eightChar.hour.heavenStem).name)
        assertEquals("比肩", dayStem.getTenStar(eightChar.month.heavenStem).name)
        // 地支取本气藏干论十神
        assertEquals("正官", dayStem.getTenStar(eightChar.year.earthBranch.hideHeavenStems.first().heavenStem).name)
        assertEquals("伤官", dayStem.getTenStar(eightChar.month.earthBranch.hideHeavenStems.first().heavenStem).name)
    }
}
