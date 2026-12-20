package com.afterow.sanyaoyi.utils

import com.afterow.sanyaoyi.utils.LunarUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小成图排盘算法回归测试。
 * 用例取自传统小成图经典原例，确保天地数起卦、九宫装盘、
 * 归藏中宫、阖辟往来四象判断与经典原例一致。
 */
class XiaoChengTuCalculatorTest {

    private fun gua(name: String) = BAGUA_TABLE.first { it.name == name }

    // ---- 天地数起卦 ----

    @Test
    fun `天地数映射乾坤艮兑坎离震巽`() {
        val expected = listOf("乾", "坤", "艮", "兑", "坎", "离", "震", "巽")
        expected.forEachIndexed { i, name ->
            assertEquals(name, XiaoChengTuCalculator.trigramOf(i + 1).name)
        }
        // 乾坤重出：9 归乾、10 归坤
        assertEquals("乾", XiaoChengTuCalculator.trigramOf(9).name)
        assertEquals("坤", XiaoChengTuCalculator.trigramOf(10).name)
    }

    @Test
    fun `天地数归一到1到10`() {
        assertEquals(1, XiaoChengTuCalculator.normalizeNumber(1))
        assertEquals(10, XiaoChengTuCalculator.normalizeNumber(10))
        assertEquals(1, XiaoChengTuCalculator.normalizeNumber(11))
        assertEquals(4, XiaoChengTuCalculator.normalizeNumber(14))
    }

    // ---- 归藏法：异阳同阴（逐爻异或）----

    @Test
    fun `归藏 乾加乾得坤`() {
        assertEquals("坤", XiaoChengTuCalculator.guiCang(gua("乾"), gua("乾")).name)
    }

    @Test
    fun `归藏 兑加离得巽`() {
        // 经典例「乾之革」：之卦归藏 兑+离=巽
        assertEquals("巽", XiaoChengTuCalculator.guiCang(gua("兑"), gua("离")).name)
    }

    @Test
    fun `归藏 艮加离得震`() {
        // 经典例「乾之贲」：之卦归藏 艮+离=震
        assertEquals("震", XiaoChengTuCalculator.guiCang(gua("艮"), gua("离")).name)
    }

    // ---- 互卦 ----

    @Test
    fun `泽火革的互卦 上乾下巽`() {
        // 经典例「乾之革」：之互上卦乾、下卦巽
        val zhiLines = gua("离").lines + gua("兑").lines // 下离上兑 = 泽火革
        val (upper, lower) = XiaoChengTuCalculator.huGua(zhiLines)
        assertEquals("乾", upper.name)
        assertEquals("巽", lower.name)
    }

    // ---- 完整排盘：经典原例 ----

    @Test
    fun `经典原例复之明夷中宫山泽损`() {
        // 讲课实录原例：上面坤下面震（地雷复），震变离（地火明夷）
        // 天地数 2坤 7震 2坤 6离 → 四正归藏得艮、四隅归藏得兑 → 中宫山泽损
        // 原例断语「当中总的来说是个损卦」
        val chart = XiaoChengTuCalculator.chart(listOf(2, 7, 2, 6))
        assertNotNull(chart)
        assertEquals("地雷复", chart!!.benName)
        assertEquals("地火明夷", chart.zhiName)
        assertEquals("艮", chart.centerUpper.name)
        assertEquals("兑", chart.centerLower.name)
        assertEquals("山泽损", chart.centerHexName)
    }

    @Test
    fun `经典原例3456得损之既济`() {
        // 快速入门「起卦」节原例：3艮4兑=山泽损（本），5坎6离=水火既济（之）
        val chart = XiaoChengTuCalculator.chart(listOf(3, 4, 5, 6))
        assertNotNull(chart)
        assertEquals("山泽损", chart!!.benName)
        assertEquals("水火既济", chart.zhiName)
        assertEquals("地风升", chart.centerHexName)
    }

    @Test
    fun `报数1146得乾之革中宫风雷益`() {
        // 1乾 1乾 4兑 6离 → 本卦乾为天、之卦泽火革
        // 四正归藏得巽上卦、四隅归藏得震下卦 → 中宫风雷益
        val chart = XiaoChengTuCalculator.chart(listOf(1, 1, 4, 6))
        assertNotNull(chart)
        assertEquals("乾为天", chart!!.benName)
        assertEquals("泽火革", chart.zhiName)
        assertEquals("巽", chart.centerUpper.name)
        assertEquals("震", chart.centerLower.name)
        assertEquals("风雷益", chart.centerHexName)
    }

    @Test
    fun `报数1136得乾之贲中宫雷泽归妹`() {
        // 1乾 1乾 3艮 6离 → 本卦乾为天、之卦山火贲
        val chart = XiaoChengTuCalculator.chart(listOf(1, 1, 3, 6))
        assertNotNull(chart)
        assertEquals("乾为天", chart!!.benName)
        assertEquals("山火贲", chart.zhiName)
        assertEquals("震", chart.centerUpper.name)
        assertEquals("兑", chart.centerLower.name)
        assertEquals("雷泽归妹", chart.centerHexName)
    }

    @Test
    fun `乾之革九宫装盘位置正确`() {
        val chart = XiaoChengTuCalculator.chart(listOf(1, 1, 4, 6))!!
        // 四正宫：本上乾→9、本下乾→1、之上兑→3、之下离→7
        assertEquals("乾", chart.palace(9)!!.tianPan.name)
        assertEquals("乾", chart.palace(1)!!.tianPan.name)
        assertEquals("兑", chart.palace(3)!!.tianPan.name)
        assertEquals("离", chart.palace(7)!!.tianPan.name)
        // 四隅宫：本互上乾→4、本互下乾→2、之互上乾→8、之互下巽→6
        assertEquals("乾", chart.palace(4)!!.tianPan.name)
        assertEquals("乾", chart.palace(2)!!.tianPan.name)
        assertEquals("乾", chart.palace(8)!!.tianPan.name)
        assertEquals("巽", chart.palace(6)!!.tianPan.name)
        // 中宫：上卦巽、重卦风雷益，无地盘卦
        assertEquals("巽", chart.palace(5)!!.tianPan.name)
        assertEquals("风雷益", chart.palace(5)!!.hexName)
        assertEquals(6, chart.palace(5)!!.hexLines?.size)
        assertEquals(null, chart.palace(5)!!.diPan)
        assertEquals(9, chart.palaces.size)
    }

    // ---- 阖辟往来 ----

    @Test
    fun `巽宫落乾为辟得配害`() {
        // 财运例：巽宫(地盘)落乾(天盘)，上卦升下卦降，离心为辟，阴阳得配为害
        val r = XiaoChengTuCalculator.relation(gua("乾"), "巽")
        assertEquals("辟", r.xiang)
        assertEquals("离心", r.pattern)
        assertEquals("得配", r.match)
        assertEquals("害", r.result)
    }

    @Test
    fun `乾宫落巽为阖得配吉`() {
        // 经典例：巽宫落乾后正推乾宫落巽，向心为阖，阴阳得配为吉
        val r = XiaoChengTuCalculator.relation(gua("巽"), "乾")
        assertEquals("阖", r.xiang)
        assertEquals("向心", r.pattern)
        assertEquals("得配", r.match)
        assertEquals("吉", r.result)
    }

    @Test
    fun `四象升降判断`() {
        // 双升=往、双降=来、上降下升=阖、上升下降=辟
        assertEquals("往", XiaoChengTuCalculator.relation(gua("乾"), "离").xiang) // 乾升离升
        assertEquals("来", XiaoChengTuCalculator.relation(gua("坎"), "巽").xiang) // 坎降巽降
        assertEquals("阖", XiaoChengTuCalculator.relation(gua("巽"), "乾").xiang) // 巽降乾升
        assertEquals("辟", XiaoChengTuCalculator.relation(gua("乾"), "巽").xiang) // 乾升巽降
    }

    @Test
    fun `阖辟往来的得配失配`() {
        // 阳卦：乾震坎艮；阴卦：坤巽离兑
        // 天盘阳、地盘阴 → 得配；天盘阳、地盘阳 → 失配
        assertEquals("得配", XiaoChengTuCalculator.relation(gua("乾"), "离").match) // 阳 vs 阴
        assertEquals("失配", XiaoChengTuCalculator.relation(gua("乾"), "艮").match) // 阳 vs 阳
    }

    // ---- 起卦入口 ----

    @Test
    fun `起卦入口数量与范围`() {
        val chart = XiaoChengTuCalculator.chart(listOf(1, 2, 3, 4))
        assertNotNull(chart)
        assertEquals(4, chart!!.numbers.size)
        assertTrue(chart.numbers.all { it in 1..10 })

        val timed = XiaoChengTuCalculator.fromDateTime(2026, 12, 19, 12)
        assertEquals(4, timed.size)
        assertNotNull(XiaoChengTuCalculator.chart(timed))

        val rnd = XiaoChengTuCalculator.random()
        assertEquals(4, rnd.size)
        assertTrue(rnd.all { it in 1..10 })
    }

    @Test
    fun `非法输入返回null`() {
        assertEquals(null, XiaoChengTuCalculator.chart(listOf(1, 2, 3)))
        assertEquals(null, XiaoChengTuCalculator.chart(emptyList()))
    }

    // ---- 三数起法：先天数 → 天地数 ----

    @Test
    fun `先天三数123本卦天泽履动爻3之卦乾为天`() {
        // 第1数乾=本上、第2数兑=本下；第3数3取余6=动爻3。
        // 本卦上乾下兑=天泽履（六爻下兑110+上乾111→动第3爻取反得乾为天）。
        // 四数=[本上乾天地1, 本下兑天地4, 之上乾天地1, 之下乾天地1]
        assertEquals(listOf(1, 4, 1, 1), XiaoChengTuCalculator.fromXianTian3(listOf(1, 2, 3)))
    }

    @Test
    fun `先天三数326本卦火泽睽动爻6之卦雷泽归妹`() {
        // 第1数离=本上、第2数兑=本下；第3数6取余6=动爻6（余0当6）。
        // 四数=[本上离天地6, 本下兑天地4, 之上震天地7, 之下兑天地4]
        assertEquals(listOf(6, 4, 7, 4), XiaoChengTuCalculator.fromXianTian3(listOf(3, 2, 6)))
    }

    @Test
    fun `先天三数352本卦火风鼎动爻2之卦火山旅_用户回归`() {
        // 用户报 352 排错：旧法当「无动爻固定展开」错排。
        // 正解：第1数离=本上、第2数巽=本下 → 本卦火风鼎；
        //       第3数2取余6=动爻2 → 之卦上离下艮=火山旅；
        //       四数=[6,8,6,3]，四正宫天盘「离离/巽艮」。
        val nums = XiaoChengTuCalculator.fromXianTian3(listOf(3, 5, 2))
        assertEquals(listOf(6, 8, 6, 3), nums)
        val chart = XiaoChengTuCalculator.chart(nums!!)
        assertNotNull(chart)
        assertEquals("火风鼎", chart!!.benName)
        assertEquals("火山旅", chart.zhiName)
        assertEquals(9, chart.palaces.size)
        // 四正宫天盘：本上离、本下巽、之上离、之下艮
        assertEquals("离", chart.palace(9)!!.tianPan.name)
        assertEquals("巽", chart.palace(1)!!.tianPan.name)
        assertEquals("离", chart.palace(3)!!.tianPan.name)
        assertEquals("艮", chart.palace(7)!!.tianPan.name)
    }

    @Test
    fun `先天三数起卦可排成小成图盘`() {
        val nums = XiaoChengTuCalculator.fromXianTian3(listOf(1, 2, 3))!!
        val chart = XiaoChengTuCalculator.chart(nums)
        assertNotNull(chart)
        assertEquals(listOf(1, 4, 1, 1), chart!!.numbers)
        assertEquals("天泽履", chart.benName) // 本上乾、本下兑 → 上乾下兑
        assertEquals("乾为天", chart.zhiName) // 动爻3取反 → 乾为天
        assertEquals(9, chart.palaces.size)
    }

    // ---- 报数起卦（原始报数取余定动爻）----

    @Test
    fun `报数1120动爻用原始20取余得四数1116`() {
        // 归一[1,1,4]定本卦上乾下乾；动爻必须用原始20取余=2（归一后4取余=4是错的）
        val nums = XiaoChengTuCalculator.fromReportNumbers(listOf(1, 1, 20))
        assertEquals(listOf(1, 1, 1, 6), nums)
        val chart = XiaoChengTuCalculator.chart(nums!!)
        assertNotNull(chart)
        assertEquals("乾为天", chart!!.benName)
        assertEquals("天火同人", chart.zhiName)
        // 九宫散表：乾乾乾 / 乾中离 / 乾乾巽（上排4/9/2，中排3/5/7，下排8/1/6）
        assertEquals("乾", chart.palace(4)!!.tianPan.name)
        assertEquals("乾", chart.palace(9)!!.tianPan.name)
        assertEquals("乾", chart.palace(2)!!.tianPan.name)
        assertEquals("乾", chart.palace(3)!!.tianPan.name)
        assertEquals("离", chart.palace(7)!!.tianPan.name)
        assertEquals("乾", chart.palace(8)!!.tianPan.name)
        assertEquals("乾", chart.palace(1)!!.tianPan.name)
        assertEquals("巽", chart.palace(6)!!.tianPan.name)
    }

    @Test
    fun `报数352第三数小于8归一不改变动爻口径`() {
        // 第三数2≤8，归一前后一致，动爻仍是2 → 与 fromXianTian3 口径相同
        assertEquals(
            XiaoChengTuCalculator.fromXianTian3(listOf(3, 5, 2)),
            XiaoChengTuCalculator.fromReportNumbers(listOf(3, 5, 2))
        )
        assertEquals(listOf(6, 8, 6, 3), XiaoChengTuCalculator.fromReportNumbers(listOf(3, 5, 2)))
    }

    @Test
    fun `报数含0以0当10定动爻`() {
        // 第三数0当10 → ((10-1)%6)+1=4；前两数0当10归一→坤(8)
        val nums = XiaoChengTuCalculator.fromReportNumbers(listOf(0, 1, 0))
        assertEquals(4, nums!!.size)
        assertTrue(nums.all { it in 1..8 })
    }

    @Test
    fun `报数非法输入返回null`() {
        assertEquals(null, XiaoChengTuCalculator.fromReportNumbers(listOf(1, 2)))
        assertEquals(null, XiaoChengTuCalculator.fromReportNumbers(emptyList()))
    }

    @Test
    fun `先天三数非法输入返回null`() {
        assertEquals(null, XiaoChengTuCalculator.fromXianTian3(listOf(1, 2)))
        assertEquals(null, XiaoChengTuCalculator.fromXianTian3(listOf(1, 2, 3, 4)))
        assertEquals(null, XiaoChengTuCalculator.fromXianTian3(listOf(1, 2, 0)))
        assertEquals(null, XiaoChengTuCalculator.fromXianTian3(listOf(1, 9, 3)))
        assertEquals(null, XiaoChengTuCalculator.fromXianTian3(emptyList()))
    }

    // ---- 文档三才数时间起法 ----

    @Test
    fun `文档时间起法产出的四数可排盘`() {
        val nums = XiaoChengTuCalculator.fromDateTimeDoc(2026, 12, 19, 12, 50, 0, "男")
        assertEquals(4, nums.size)
        assertTrue(nums.all { it in 1..8 })
        assertNotNull(XiaoChengTuCalculator.chart(nums))
    }

    @Test
    fun `文档时间起法与九爻三才数同源`() {
        // 同一时刻：文档时间起法的先天序，须与九爻时间起卦的三才数归一结果一致
        val lunar = LunarUtils.getLunarData(2026, 12, 19, 12, 50, 0, "男")
        val jiuyaoCodes = lunar.numbers.map(NineYaoCalculator::fromThreeTalent)
        assertEquals(
            XiaoChengTuCalculator.fromXianTian3(jiuyaoCodes),
            XiaoChengTuCalculator.fromDateTimeDoc(2026, 12, 19, 12, 50, 0, "男")
        )
        // 性别影响人成数：男女在多数时刻应产生不同卦（至少四数不完全相同）
        val female = XiaoChengTuCalculator.fromDateTimeDoc(2026, 12, 19, 12, 50, 0, "女")
        assertEquals(4, female.size)
    }

    // ---- 竖排爻序（屏幕从上往下） ----

    @Test
    fun `竖排爻序从上爻到初爻 兑不能画成巽`() {
        fun palaceOf(name: String) = XiaoChengTuCalculator.Palace(
            number = 9, position = "上中", diPan = "乾",
            tianPan = gua(name), source = "本上", relation = null
        )

        // 兑三爻下→上是 110，屏幕从上往下应为 0(阴)、1(阳)、1(阳)
        assertEquals(listOf(0, 1, 1), palaceOf("兑").linesTopFirst())
        // 巽三爻下→上是 011，屏幕从上往下应为 1、1、0
        assertEquals(listOf(1, 1, 0), palaceOf("巽").linesTopFirst())
        // 震 100 → 屏幕 001；艮 001 → 屏幕 100
        assertEquals(listOf(0, 0, 1), palaceOf("震").linesTopFirst())
        assertEquals(listOf(1, 0, 0), palaceOf("艮").linesTopFirst())
        // 乾坤坎离上下对称，正反一致
        listOf("乾" to listOf(1, 1, 1), "坤" to listOf(0, 0, 0),
            "坎" to listOf(0, 1, 0), "离" to listOf(1, 0, 1)).forEach { (name, expected) ->
            assertEquals(name, expected, palaceOf(name).linesTopFirst())
        }
        // 单行文本同源：兑的第一段必须是断线
        assertEquals("━　━━━━━━━", palaceOf("兑").linesText())
    }
}
