package com.afterow.sanyaoyi

import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import com.afterow.sanyaoyi.utils.NineYaoPoems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 解卦诗 assets 完整性测试。
 * 校验数百卦诗能正确加载，且文档中数例的卦诗与原文一致。
 */
@RunWith(RobolectricTestRunner::class)
class NineYaoPoemsTest {

    @Before
    fun setup() {
        NineYaoPoems.init(ApplicationProvider.getApplicationContext())
        NineYaoPoems.load(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `解卦诗数据可加载且覆盖全部512卦`() {
        assertEquals("应加载完整 512 卦", 512, NineYaoPoems.size())
        // 上/中/下三位各取 1-8，全部 512 种卦序都应有诗
        for (a in 1..8) for (b in 1..8) for (c in 1..8) {
            val code = "$a$b$c"
            assertNotNull("卦 $code 缺少解卦诗", NineYaoPoems.poem(code))
        }
    }

    @Test
    fun `数例735艮离巽卦诗与文档一致`() {
        val poem = NineYaoPoems.poem("735")
        assertNotNull(poem)
        assertEquals("艮离巽", poem!!.gua)
        assertEquals(4, poem.lines.size)
        assertEquals("地虽临危不远行", poem.lines[0])
        assertTrue(poem.readings.isNotEmpty())
    }

    @Test
    fun `乾为乾卦诗首句正确`() {
        val poem = NineYaoPoems.poem("111")
        assertNotNull(poem)
        assertEquals("乾乾乾", poem!!.gua)
        assertEquals("纯刚用世惹风雷", poem.lines[0])
    }

    @Test
    fun `标准七言卦诗句恰为七字`() {
        // APP 原文里绝大多数是七言；少数八言或三言前缀的卦按 APP 原样保留（下面另测）
        listOf("111", "124", "235", "735", "888").forEach { code ->
            NineYaoPoems.poem(code)?.lines?.forEach { line ->
                assertEquals("卦 $code 诗「$line」应为七言", 7, line.length)
            }
        }
    }

    @Test
    fun `诗句忠实于APP原文且保留原始字数`() {
        // 八言句按 APP 原样保留，不硬掰成七言
        val baYan = NineYaoPoems.poem("273")!!
        assertEquals(8, baYan.lines[0].length)
        assertTrue(baYan.lines.all { it.length == 8 })

        // 318/587：APP 与 OCR 不一致，按用户裁定采用 OCR 的四句七言
        listOf("318", "587").forEach { code ->
            val poem = NineYaoPoems.poem(code)!!
            assertEquals("卦 $code 应为四句", 4, poem.lines.size)
            assertTrue("卦 $code 应为七言", poem.lines.all { it.length == 7 })
        }

        // 全体 512 卦：每句均为纯汉字、非空，不少于 4 句
        for (a in 1..8) for (b in 1..8) for (c in 1..8) {
            val code = "$a$b$c"
            val poem = NineYaoPoems.poem(code)!!
            assertTrue("卦 $code 诗句数不足 4", poem.lines.size >= 4)
            poem.lines.forEach { line ->
                assertTrue("卦 $code 含非汉字或空句: $line", line.isNotEmpty() && line.all { it in '\u4e00'..'\u9fff' })
            }
        }
    }

    /** 归一 OCR 噪声，便于把实时计算断语与原书静态表比对 */
    private fun normalize(raw: String): String {
        var s = raw.trim().trim('。', '“', '”', '.', '|', '，')
        s = s.replace("大道", "大顺").replace("多道", "多顺").replace("多首", "多顺")
        if (s.isNotEmpty() && s[0] in listOf('道', '首', '闻')) s = "逆" + s.drop(1)
        return s
    }

    @Test
    fun `实时断语计算与原书静态表多数一致`() {
        // 逐卦核对：断语由九爻状态算出，结果应与从原书提取的断语大体吻合（容许少量 OCR 噪声）
        var checked = 0
        var matched = 0
        for (code in listOf("111", "112", "113", "128", "222", "735", "763", "888")) {
            val poem = NineYaoPoems.poem(code) ?: continue
            val computed = NineYaoCalculator.chart(code.map { it - '0' })?.readings() ?: continue
            poem.readings.forEach { raw ->
                val key = raw.substringBefore(':').trim()
                val calc = computed.firstOrNull { it.key == key } ?: return@forEach
                checked++
                if (normalize(raw.substringAfter(':').trim()) == normalize(calc.text)) matched++
            }
        }
        assertTrue("实时断语应与原书静态表多数一致，实际 $matched/$checked", checked > 0 && matched * 2 >= checked)
    }
}
