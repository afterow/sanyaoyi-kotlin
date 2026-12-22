package com.afterow.sanyaoyi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.utils.ShenSha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 问真盘面之外、按《三命通会》《渊海子平》等古籍原文补判的新神煞规则测试。
 * 全部要求纯公式推算结果与古书逐干/逐支列举值完全一致。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShenShaClassicalTest {

    private val stems = "甲乙丙丁戊己庚辛壬癸"
    private val branches = "子丑寅卯辰巳午未申酉戌亥"

    /** 指定天干、地支组成合法六十甲子（阴阳不匹配时抛出测试错误，防止造出非法柱） */
    private fun pillar(stem: String, branch: String): String {
        assertEquals("非法干支组合 $stem$branch", 0, (stems.indexOf(stem) - branches.indexOf(branch)) % 2)
        return stem + branch
    }

    /** 指定地支，配一个同阴阳的固定天干（不影响按地支起算的规则） */
    private fun withBranch(branch: String): String =
        (if (branches.indexOf(branch) % 2 == 0) "甲" else "乙") + branch

    private fun compute(y: String, m: String, d: String, h: String): List<List<String>> =
        ShenSha.computeByName(listOf(y, m, d, h), true)

    @Test
    fun `新增七项均入清单且带多首口诀与分类`() {
        val names = listOf("天福贵人", "攀鞍", "暗金的煞", "雷霆煞", "阴阳煞", "截路空亡", "病符煞")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ShenSha.loadDescriptions(ctx)
        names.forEach { name ->
            assertTrue("$name 应在 ORDER", ShenSha.ALL_NAMES.contains(name))
            assertTrue("$name 应在 EXTRA_NAMES", ShenSha.EXTRA_NAMES.contains(name))
            val d = ShenSha.desc(name)
            assertTrue("$name 应有释义", d != null)
            assertTrue("$name 应至少两首古诀，实际 ${d!!.classics.size}", d.classics.size >= 2)
            assertTrue("$name 查法非空", d.rule.isNotBlank())
            assertTrue("$name 应有分类", ShenSha.categoryOf(name) != "杂煞")
        }
    }

    @Test
    fun `天福贵人十干正官之禄全对`() {
        val expected = mapOf(
            "甲" to "酉", "乙" to "申", "丙" to "子", "丁" to "亥", "戊" to "卯",
            "己" to "寅", "庚" to "午", "辛" to "巳", "壬" to "午", "癸" to "巳"
        )
        expected.forEach { (st, target) ->
            // 日干固定为丙（丙天福在子），时支逐一轮转十二支，按基准干查各柱地支精确核对
            val day = pillar("丙", "戌")
            for (b in 0 until 12) {
                val hb = branches[b]
                val hour = withBranch(hb.toString())
                val year = pillar(st, if (stems.indexOf(st) % 2 == 0) "子" else "丑")
                val res = compute(year, "甲寅", day, hour)
                // 年支为子/丑时，若年支恰为目标支，年柱也会中（stemBoth 不跳年柱），一并按地支精确核对
                res.forEachIndexed { idx, list ->
                    val branchHere = listOf(year, "甲寅", day, hour)[idx].last().toString()
                    // 日干固定为丙（目标子），故子支无论年干为何都会由日干丙命中天福
                    val expectedHit = branchHere == target || branchHere == "子"
                    assertEquals("${st} 干查 $branchHere 柱（目标 $target）", expectedHit, "天福贵人" in list)
                }
            }
        }
    }

    @Test
    fun `攀鞍为驿马后一位且年日支同查`() {
        // 子年驿马在寅，攀鞍在丑；月支丑应落攀鞍，年柱甲子本身不落
        assertTrue(compute("甲子", "乙丑", "丁卯", "戊申")[1].contains("攀鞍"))
        assertFalse(compute("甲子", "乙丑", "丁卯", "戊申")[0].contains("攀鞍"))
        // 日支午（寅午戌）攀鞍在未，时支未应落攀鞍
        assertTrue(compute("甲子", "丁卯", "丙午", "乙未")[3].contains("攀鞍"))
        // 子年见寅是驿马本身，不是攀鞍
        assertFalse(compute("甲子", "丙寅", "丁卯", "戊申")[1].contains("攀鞍"))
    }

    @Test
    fun `暗金的煞按四仲四孟四季分组且不落年柱`() {
        // 子年（四仲）目标巳：时支巳落，年柱不落
        assertTrue(compute("甲子", "丙寅", "丁卯", "己巳")[3].contains("暗金的煞"))
        // 丑年（四季）目标丑：年柱乙丑不落，时支丑落
        assertFalse(compute("乙丑", "丙寅", "丁卯", "戊子")[0].contains("暗金的煞"))
        assertTrue(compute("乙丑", "丙寅", "丁卯", "辛丑")[3].contains("暗金的煞"))
        // 寅年（四孟）目标酉：申时不落，酉时落
        assertTrue(compute("丙寅", "甲午", "丁卯", "己酉")[3].contains("暗金的煞"))
        assertFalse(compute("丙寅", "甲午", "丁卯", "戊申")[3].contains("暗金的煞"))
    }

    @Test
    fun `雷霆煞十二月逐月核对`() {
        val expected = mapOf(
            "寅" to "子", "卯" to "寅", "辰" to "辰", "巳" to "午",
            "午" to "申", "未" to "戌", "申" to "子", "酉" to "寅",
            "戌" to "辰", "亥" to "午", "子" to "申", "丑" to "戌"
        )
        expected.forEach { (mb, target) ->
            val m = withBranch(mb)
            val res = compute("戊申", m, "丁卯", withBranch(target))
            // 四柱中地支为 target 的柱都应落雷霆煞，其余不落（月柱本身地支为 mb，若 mb==target 月柱也会落）
            val branchesOf = listOf("戊申", m, "丁卯", withBranch(target)).map { it.last().toString() }
            res.forEachIndexed { idx, list ->
                val leExpected: Boolean = branchesOf[idx] == target
                val leActual: Boolean = list.contains("雷霆煞")
                assertEquals("月支 $mb 查 ${branchesOf[idx]} 柱（目标 $target）", leExpected, leActual)
            }
        }
    }

    @Test
    fun `阴阳煞只查丙子戊午日柱`() {
        assertTrue(compute("甲子", "丙寅", "丙子", "甲午")[2].contains("阴阳煞"))
        assertTrue(compute("甲子", "丙寅", "戊午", "甲寅")[2].contains("阴阳煞"))
        assertFalse(compute("甲子", "丙寅", "丙戌", "甲午")[2].contains("阴阳煞"))
        // 时柱虽为戊午也不落（只落日柱）
        assertFalse(compute("甲子", "丙寅", "甲子", "戊午")[3].contains("阴阳煞"))
    }

    @Test
    fun `截路空亡五鼠遁壬癸时全对且只落时柱`() {
        val expected = mapOf(
            "甲" to setOf("申", "酉"), "己" to setOf("申", "酉"),
            "乙" to setOf("午", "未"), "庚" to setOf("午", "未"),
            "丙" to setOf("辰", "巳"), "辛" to setOf("辰", "巳"),
            "丁" to setOf("寅", "卯"), "壬" to setOf("寅", "卯"),
            "戊" to setOf("戌", "亥"), "癸" to setOf("戌", "亥")
        )
        expected.forEach { (daySt, targets) ->
            val start = (stems.indexOf(daySt) % 5) * 2
            val dayBranch = if (stems.indexOf(daySt) % 2 == 0) "子" else "丑"
            val day = pillar(daySt, dayBranch)
            for (h in 0 until 12) {
                val hs = stems[(start + h) % 10]
                val hour = pillar(hs.toString(), branches[h].toString())
                // 年柱固定含申、月柱固定含申，验证「只以日取时」，年、月、日三支即使落在目标支上也不判
                val y = withBranch("申")
                val m = withBranch(if ("申" in targets) "申" else branches[h].toString())
                val res = compute(y, m, day, hour)
                val hitExpected: Boolean = branches[h].toString() in targets
                val hitActual: Boolean = res[3].contains("截路空亡")
                assertEquals("$day 日 $hour 时截路空亡", hitExpected, hitActual)
                for (i in 0..2) {
                    assertFalse("截路空亡只应落时柱，第 $i 柱不应落", "截路空亡" in res[i])
                }
            }
        }
    }

    @Test
    fun `病符煞为太岁后一辰且不落年柱`() {
        // 子年病符在亥：月支亥、时支亥落，年柱甲子不落
        assertTrue(compute("甲子", "乙亥", "丁卯", "壬子")[1].contains("病符煞"))
        assertFalse(compute("甲子", "丙寅", "丁卯", "壬午")[0].contains("病符煞"))
        // 丑年病符在子：时支子落
        assertTrue(compute("乙丑", "丙寅", "丁卯", "庚子")[3].contains("病符煞"))
        assertFalse(compute("乙丑", "丙寅", "丁卯", "壬寅")[3].contains("病符煞"))
    }

    @Test
    fun `再增六项入清单且口诀与分类齐全`() {
        val multi = listOf("月空", "暗禄", "官符煞", "死符煞", "隔角")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ShenSha.loadDescriptions(ctx)
        multi.forEach { name ->
            assertTrue("$name 应在 ORDER", ShenSha.ALL_NAMES.contains(name))
            assertTrue("$name 应在 EXTRA_NAMES", ShenSha.EXTRA_NAMES.contains(name))
            val d = ShenSha.desc(name)
            assertTrue("$name 应有释义", d != null)
            assertTrue("$name 应至少两首古诀，实际 ${d!!.classics.size}", d.classics.size >= 2)
            assertTrue("$name 查法非空", d.rule.isNotBlank())
            assertTrue("$name 应有分类", ShenSha.categoryOf(name) != "杂煞")
        }
        // 禄九天古书专载仅一条《三命铃》原文，如实保留一条，并在详解说明
        val lt = ShenSha.desc("禄九天")!!
        assertEquals(1, lt.classics.size)
        assertTrue(lt.detail.contains("如实保留一条"))
    }

    @Test
    fun `月空十二月逐月与月德之冲全对`() {
        val expected = mapOf(
            "寅" to "壬", "卯" to "庚", "辰" to "丙", "巳" to "甲",
            "午" to "壬", "未" to "庚", "申" to "丙", "酉" to "甲",
            "戌" to "壬", "亥" to "庚", "子" to "丙", "丑" to "甲"
        )
        expected.forEach { (mb, target) ->
            val m = withBranch(mb)
            for (i in 0 until 10) {
                val st = stems[i].toString()
                val hourBr = branches[i].toString()
                val hour = pillar(st, hourBr)
                val y = "辛丑"
                val d = "丁卯"
                val res = compute(y, m, d, hour)
                val allStems = listOf(y, m, d, hour).map { it.first().toString() }
                res.forEachIndexed { idx, list ->
                    assertEquals("月支 $mb 月空 $target，第 $idx 柱干 ${allStems[idx]}",
                        allStems[idx] == target, list.contains("月空"))
                }
            }
        }
    }

    @Test
    fun `暗禄十干为禄支六合全对`() {
        val expected = mapOf(
            "甲" to "亥", "乙" to "戌", "丙" to "申", "丁" to "未", "戊" to "申",
            "己" to "未", "庚" to "巳", "辛" to "辰", "壬" to "寅", "癸" to "丑"
        )
        expected.forEach { (st, target) ->
            val yearBr = if (stems.indexOf(st) % 2 == 0) "寅" else "丑"
            val year = pillar(st, yearBr)
            val dayTarget = "巳" // 日干固定庚的暗禄在巳
            val day = "庚申"
            val union = setOf(target, dayTarget)
            for (bIdx in 0 until 12) {
                val hour = withBranch(branches[bIdx].toString())
                val m = "戊午"
                val res = compute(year, m, day, hour)
                val bs = listOf(year, m, day, hour).map { it.last().toString() }
                res.forEachIndexed { idx, list ->
                    assertEquals("$st 暗禄 $target，第 $idx 柱支 ${bs[idx]}",
                        bs[idx] in union, list.contains("暗禄"))
                }
            }
        }
    }

    @Test
    fun `禄九天十干为禄后一辰全对`() {
        val expected = mapOf(
            "甲" to "丑", "乙" to "寅", "丙" to "辰", "丁" to "巳", "戊" to "辰",
            "己" to "巳", "庚" to "未", "辛" to "申", "壬" to "戌", "癸" to "亥"
        )
        expected.forEach { (st, target) ->
            val yearBr = if (stems.indexOf(st) % 2 == 0) "子" else "丑"
            val year = pillar(st, yearBr)
            val day = "丁卯"
            val union = setOf(target, "巳")
            for (bIdx in 0 until 12) {
                val hour = withBranch(branches[bIdx].toString())
                val m = "庚戌"
                val res = compute(year, m, day, hour)
                val bs = listOf(year, m, day, hour).map { it.last().toString() }
                res.forEachIndexed { idx, list ->
                    assertEquals("$st 禄九天 $target，第 $idx 柱支 ${bs[idx]}",
                        bs[idx] in union, list.contains("禄九天"))
                }
            }
        }
    }

    @Test
    fun `官符煞太岁起第五辰只落日时及岁运`() {
        for (yb in 0 until 12) {
            val y = withBranch(branches[yb].toString())
            val target = branches[(yb + 4) % 12].toString()
            val other = branches[(yb + 7) % 12].toString()
            val ybStr = branches[yb].toString()
            // 年柱月支同时为目标支时，年柱和月柱均不落官符煞
            val r1 = compute(y, withBranch(target), withBranch(other), withBranch(other))
            assertFalse(r1[0].contains("官符煞"))
            assertFalse(r1[1].contains("官符煞"))
            // 日、时支为目标支时，日、时两柱均落
            val r2 = compute(y, withBranch(other), withBranch(target), withBranch(target))
            assertFalse(r2[0].contains("官符煞"))
            assertFalse(r2[1].contains("官符煞"))
            assertTrue(r2[2].contains("官符煞"))
            assertTrue(r2[3].contains("官符煞"))
        }
        // 验证实际落在指定年份（子年官符在辰）不与乙丑年混淆：以甲子年辰时复核
        assertTrue(compute("甲子", "丙寅", "丁卯", "戊辰")[3].contains("官符煞"))
    }

    @Test
    fun `死符煞为病符对冲落月日时不落年`() {
        val expectedList = listOf("巳", "午", "未", "申", "酉", "戌", "亥", "子", "丑", "寅", "卯", "辰")
        for (yb in 0 until 12) {
            val target = expectedList[yb]
            val y = withBranch(branches[yb].toString())
            val res = compute(y, withBranch(target), withBranch(target), withBranch(target))
            assertFalse(res[0].contains("死符煞"))
            assertTrue(res[1].contains("死符煞"))
            assertTrue(res[2].contains("死符煞"))
            assertTrue(res[3].contains("死符煞"))
        }
        assertTrue(compute("甲子", "丁巳", "戊午", "己未")[1].contains("死符煞"))
        assertFalse(compute("甲子", "丁亥", "戊午", "己未")[1].contains("死符煞"))
    }

    @Test
    fun `隔角日时间隔一字全组合核对`() {
        val y = "戊子"
        val m = "壬午"
        for (db in 0 until 12) {
            val dayBr = branches[db].toString()
            for (hb in 0 until 12) {
                val hourBr = branches[hb].toString()
                val d = withBranch(dayBr)
                val h = withBranch(hourBr)
                val res = compute(y, m, d, h)
                val shouldHit = (hb - db).mod(12) == 2
                assertFalse("年柱不应落隔角", res[0].contains("隔角"))
                assertFalse("月柱不应落隔角", res[1].contains("隔角"))
                assertEquals("日支 $dayBr 时支 $hourBr 隔角", shouldHit, res[2].contains("隔角"))
                assertEquals("日支 $dayBr 时支 $hourBr 时柱隔角", shouldHit, res[3].contains("隔角"))
            }
        }
    }

    @Test
    fun `神煞清单总数与补判项归类一致`() {
        assertEquals(74, ShenSha.ALL_NAMES.size)
        assertEquals(74, ShenSha.ALL_NAMES.toSet().size)
        assertEquals(19, ShenSha.EXTRA_NAMES.size)
        assertEquals(19, ShenSha.EXTRA_NAMES.toSet().size)
        assertTrue(ShenSha.EXTRA_NAMES.all { it in ShenSha.ALL_NAMES })
        // 问真同口径恰为 55 项
        assertEquals(55, ShenSha.ALL_NAMES.count { it !in ShenSha.EXTRA_NAMES })
    }

    @Test
    fun `六厄三合局死位全组合与不落本基准柱核对`() {
        val expected = mapOf(
            "申" to "卯", "子" to "卯", "辰" to "卯",
            "寅" to "酉", "午" to "酉", "戌" to "酉",
            "亥" to "午", "卯" to "午", "未" to "午",
            "巳" to "子", "酉" to "子", "丑" to "子"
        )
        // 遍历年支 × 日支 × 部分时支（含 extras 两柱），按原规则独立算出期望落位逐柱断言
        for (yb in branches.indices) {
            for (db in branches.indices) {
                val ybStr = branches[yb].toString()
                val dbStr = branches[db].toString()
                val tY = expected.getValue(ybStr)
                val tD = expected.getValue(dbStr)
                val pillars = listOf(
                    withBranch(ybStr), withBranch("寅"), withBranch(dbStr), withBranch("午"),
                    withBranch(tY), withBranch(tD)
                )
                val res = ShenSha.computeByName(pillars, true)
                for (i in pillars.indices) {
                    val br = pillars[i].last().toString()
                    val hit = if (i < 4) (i != 0 && br == tY) || (i != 2 && br == tD) else br in setOf(tY, tD)
                    assertEquals("$ybStr 年 $dbStr 日 第 $i 柱（$br）六厄", hit, res[i].contains("六厄"))
                }
            }
        }
    }
}
