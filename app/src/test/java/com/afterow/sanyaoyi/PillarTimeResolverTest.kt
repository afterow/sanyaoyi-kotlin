package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.PillarTimeResolver
import org.junit.Assert.assertEquals
import org.junit.Test

/** 四柱反推公历：用户滚动干支后就近还原出一个合法公历时刻 */
class PillarTimeResolverTest {

    @Test
    fun `问真样例四柱反推`() {
        val t = PillarTimeResolver.resolve("丙午", "庚子", "壬戌", "癸卯", 2026)
        assertEquals("2026-12-14T05:00", t.toString())
    }

    @Test
    fun `时辰起始小时`() {
        assertEquals(0, PillarTimeResolver.hourStart(0))  // 子
        assertEquals(1, PillarTimeResolver.hourStart(1))  // 丑
        assertEquals(5, PillarTimeResolver.hourStart(3))  // 卯
        assertEquals(21, PillarTimeResolver.hourStart(11)) // 亥=21:00
    }
}
