package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.GanZhiRelation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 排盘关系连线：linksFor 结构化关系判定 */
class KeLineTest {

    @Test
    fun `天干相邻相克识别且克者作为起点`() {
        // 丙(火) 克 庚(金)：相邻第0/1列
        val r = GanZhiRelation.linksFor(listOf("丙午", "庚子", "戊申", "壬午"))
        val ke = r.stemLinks.filter { it.kind == GanZhiRelation.LinkKind.KE }
        assertTrue("丙克庚应被识别", ke.any { it.from == 0 && it.to == 1 })
    }

    @Test
    fun `只画相邻两柱关系不画跨列长线`() {
        // 丙(0) 与 壬(3) 虽相冲但跨列，不应出现跨越 0-3 的连线
        val r = GanZhiRelation.linksFor(listOf("丙午", "庚子", "庚申", "壬午"))
        assertTrue("无跨列连线", r.stemLinks.all { it.to - it.from == 1 || it.from - it.to == 1 })
        assertTrue("地支也无跨列", r.branchLinks.all { kotlin.math.abs(it.to - it.from) == 1 })
    }

    @Test
    fun `天干五合优先于相克`() {
        // 甲己合化土（合优先于甲木克己土的五行判断不存在，甲木克己土本就克），应标"合"
        val r = GanZhiRelation.linksFor(listOf("甲子", "己丑", "丙寅", "丁卯"))
        val he = r.stemLinks.filter { it.kind == GanZhiRelation.LinkKind.HE }
        assertTrue("甲己合应识别", he.any { it.detail == "土" })
        assertTrue("合优先级高于克", r.stemLinks.none { it.kind == GanZhiRelation.LinkKind.KE && setOf(it.from, it.to) == setOf(0, 1) })
    }

    @Test
    fun `地支相邻冲害刑生识别`() {
        // 午(0) 子(1) 未(2) 午(3)：午子冲、子未害、未午合
        val r = GanZhiRelation.linksFor(listOf("甲午", "丙子", "癸未", "戊午"))
        assertTrue("子午冲", r.branchLinks.any { it.kind == GanZhiRelation.LinkKind.CHONG && setOf(it.from, it.to) == setOf(0, 1) })
        assertTrue("子未害", r.branchLinks.any { it.kind == GanZhiRelation.LinkKind.HAI && setOf(it.from, it.to) == setOf(1, 2) })
    }

    @Test
    fun `半合关系单独归类徽章写半合`() {
        // 申(0) 子(1) 相邻，为申子半合水局，应标「半合」而非「合」
        val r = GanZhiRelation.linksFor(listOf("甲申", "丙子", "戊寅", "壬午"))
        val banhe = r.branchLinks.filter { it.kind == GanZhiRelation.LinkKind.BANHE }
        assertTrue("申子半合应识别为半合", banhe.any { setOf(it.from, it.to) == setOf(0, 1) && it.detail.contains("半合") })
        assertTrue("半合不应再标普通合", r.branchLinks.none { it.kind == GanZhiRelation.LinkKind.HE && setOf(it.from, it.to) == setOf(0, 1) })
    }

    @Test
    fun `每一对干支最多一条连线`() {
        val cycles = listOf("丙午", "庚子", "庚申", "壬午")
        val r = GanZhiRelation.linksFor(cycles)
        val pairs = r.stemLinks.map { setOf(it.from, it.to) }
        assertEquals("无重复列对", pairs.size, pairs.distinct().size)
    }
}
