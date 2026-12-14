package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.GanZhiRelation
import org.junit.Assert.assertEquals
import org.junit.Test

/** 原局干支关系：对照问真「基本排盘」样例（1990-01-01 己巳 丙子 丙寅 戊子） */
class GanZhiRelationTest {

    @Test
    fun `问真样例 原局关系`() {
        val r = GanZhiRelation.calculate(listOf("己巳", "丙子", "丙寅", "戊子"))
        assertEquals(listOf("无"), r.stems)
        assertEquals(listOf("子巳暗合", "寅巳相刑", "寅巳相害"), r.branches)
        assertEquals(listOf("戊子盖头", "丙子截脚"), r.pillars)
    }

    @Test
    fun `天干五合与相冲`() {
        val r = GanZhiRelation.calculate(listOf("甲子", "己丑", "丙寅", "壬辰"))
        assert(r.stems.any { it.contains("甲己合化土") })
        assert(r.stems.any { it == "丙壬相冲" })
    }

    @Test
    fun `地支三合与六冲`() {
        val r = GanZhiRelation.calculate(listOf("甲申", "丙子", "戊辰", "甲午"))
        assert(r.branches.any { it.contains("申子辰三合水局") })
        assert(r.branches.any { it == "子午相冲" })
    }
}
