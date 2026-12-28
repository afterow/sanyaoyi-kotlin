package com.afterow.sanyaoyi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 卦例卡片载荷编解码。
 *
 * 二维码是「跨设备、跨时间」的接口：编码端改一个字，别人手里的旧卡片就可能导入失败。
 * 因此这里既钉往返一致性，也钉所有拒绝路径——坏码必须回 null 让 UI 提示，
 * 不能抛异常或者悄悄导入一条半残的卦。
 */
class GuaCardCodecTest {

    private val card = GuaCardCodec.GuaCard(
        dateTime = LocalDateTime.of(2026, 12, 12, 12, 27, 0),
        lines = listOf(2, 7, 5),
        changing = listOf(1),
        source = RecordSource.TIME,
        verification = Verification.PART,
        verifyDate = "2026-12-20",
        question = "这次合作能谈成吗"
    )

    // ---------------- 往返 ----------------

    @Test
    fun `编码解码往返保留全部字段`() {
        val text = GuaCardCodec.encode(card)
        assertTrue("应带前缀", text.startsWith(GuaCardCodec.PREFIX))
        val back = GuaCardCodec.decode(text)!!
        assertEquals(card.dateTime, back.dateTime)
        assertEquals(card.lines, back.lines)
        assertEquals(card.changing, back.changing)
        assertEquals(card.source, back.source)
        assertEquals(card.verification, back.verification)
        assertEquals(card.verifyDate, back.verifyDate)
        assertEquals(card.question, back.question)
    }

    @Test
    fun `载荷体积足够小可进二维码`() {
        val text = GuaCardCodec.encode(card)
        assertTrue("带问题也应短于 200 字符，实际 ${text.length}", text.length < 200)
    }

    @Test
    fun `静卦没有动爻也能往返`() {
        val quiet = card.copy(changing = emptyList())
        val back = GuaCardCodec.decode(GuaCardCodec.encode(quiet))!!
        assertTrue(back.changing.isEmpty())
    }

    // ---------------- 问题隐私 ----------------

    @Test
    fun `关掉问题后载荷里没有原文`() {
        val text = GuaCardCodec.encode(card, includeQuestion = false)
        val back = GuaCardCodec.decode(text)!!
        assertEquals("", back.question)
        assertTrue("卦象不受影响", back.lines == card.lines)
    }

    @Test
    fun `问题超长时截断到上限`() {
        val long = card.copy(question = "问".repeat(120))
        val back = GuaCardCodec.decode(GuaCardCodec.encode(long))!!
        assertEquals(GuaCardCodec.MAX_QUESTION, back.question.length)
    }

    @Test
    fun `问题含分隔符时被替换成空格不破坏字段`() {
        val tricky = card.copy(question = "甲\u001F乙 丙|丁")
        val back = GuaCardCodec.decode(GuaCardCodec.encode(tricky))!!
        assertEquals("甲 乙 丙|丁", back.question)
        assertEquals(3, back.lines.size)
    }

    // ---------------- 拒绝路径 ----------------

    @Test
    fun `空值与无关二维码返回空`() {
        assertNull(GuaCardCodec.decode(null))
        assertNull(GuaCardCodec.decode(""))
        assertNull(GuaCardCodec.decode("https://example.com"))
        assertNull(GuaCardCodec.decode("SY9.abcdef"))
    }

    @Test
    fun `载荷被截断返回空而不再抛异常`() {
        val text = GuaCardCodec.encode(card)
        assertNull(GuaCardCodec.decode(text.take(text.length / 2)))
    }

    @Test
    fun `前缀正确但内容是随机串返回空`() {
        assertNull(GuaCardCodec.decode(GuaCardCodec.PREFIX + "bm90LWEtcmVhbC1wYXlsb2Fk"))
    }

    @Test
    fun `动爻越界返回空`() {
        // 手工拼一个第 4 爻（索引 3）的载荷：直接调 encode 造不出来，故用内部格式构造
        val bad = card.copy(changing = listOf(3))
        // encode 不校验，decode 必须拒绝
        assertNull(GuaCardCodec.decode(GuaCardCodec.encode(bad)))
    }

    @Test
    fun `爻数不足三条返回空`() {
        val bad = card.copy(lines = listOf(2, 7))
        assertNull(GuaCardCodec.decode(GuaCardCodec.encode(bad)))
    }

    @Test
    fun `起卦方式为空时回落到卦例来源`() {
        val back = GuaCardCodec.decode(GuaCardCodec.encode(card.copy(source = "")))!!
        assertEquals(RecordSource.RECORD, back.source)
    }
}
