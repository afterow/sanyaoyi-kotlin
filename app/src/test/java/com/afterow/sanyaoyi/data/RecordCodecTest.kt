package com.afterow.sanyaoyi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 卦例列表字段编解码：新格式（JSON 数组）与旧格式（逗号 / 竖线分隔）双向兼容。
 *
 * 这里是「旧数据仍能读、新数据含分隔符不损坏」的唯一防线：
 * 反序列化失败会被上层当成空列表（卦象线条、标签全丢），不会抛异常提醒用户，
 * 所以必须逐条钉住回退路径。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordCodecTest {

    // ---------------- 整数列表 ----------------

    @Test
    fun `整数列表 JSON 往返不丢值`() {
        val src = listOf(1, 0, 2, 0, 1, 2)
        val encoded = RecordCodec.encodeInts(src)
        assertEquals("应写成 JSON 数组", "[1,0,2,0,1,2]", encoded)
        assertEquals("解码应还原原列表", src, RecordCodec.decodeInts(encoded))
    }

    @Test
    fun `整数列表兼容旧逗号格式`() {
        assertEquals(listOf(1, 2, 3), RecordCodec.decodeInts("1,2,3"))
    }

    @Test
    fun `整数列表旧格式容忍空格`() {
        assertEquals(listOf(1, 2, 3), RecordCodec.decodeInts(" 1 , 2 ,3 "))
    }

    @Test
    fun `整数列表旧格式丢弃非数字片段`() {
        // 旧数据被手工编辑或拼接出错时，坏片段只应被跳过，不能整列解析失败
        assertEquals(listOf(1, 3), RecordCodec.decodeInts("1,x,3"))
    }

    @Test
    fun `整数列表空串解码为空`() {
        assertTrue("空串应解码为空列表", RecordCodec.decodeInts("").isEmpty())
        assertTrue("空 JSON 数组应解码为空列表", RecordCodec.decodeInts("[]").isEmpty())
    }

    @Test
    fun `整数列表损坏 JSON 回退为空而不是抛异常`() {
        // startsWith("[") 但结构不完整 / 元素类型不对：runCatching 兜底为空列表
        assertTrue("截断 JSON 不应崩溃", RecordCodec.decodeInts("[1,2").isEmpty())
        assertTrue("元素类型错误不应崩溃", RecordCodec.decodeInts("[\"a\",\"b\"]").isEmpty())
    }

    // ---------------- 字符串列表 ----------------

    @Test
    fun `字符串列表 JSON 往返保留分隔符`() {
        // 旧格式的最大风险：字段本身含逗号或竖线时会被切断，JSON 编码必须无损
        val src = listOf("事业,财运", "面试|能否通过", "带\"引号\"与\\反斜杠")
        val encoded = RecordCodec.encodeStrings(src)
        assertEquals("含分隔符的字段必须能无损还原", src, RecordCodec.decodeStrings(encoded))
    }

    @Test
    fun `字符串列表兼容旧竖线格式`() {
        assertEquals(listOf("甲", "乙"), RecordCodec.decodeStrings("甲|乙"))
    }

    @Test
    fun `字符串列表旧格式丢弃空片段`() {
        assertEquals(listOf("甲", "乙"), RecordCodec.decodeStrings("甲||乙"))
        assertTrue("全空竖线应解码为空列表", RecordCodec.decodeStrings("").isEmpty())
    }

    @Test
    fun `字符串列表损坏 JSON 回退为空而不是抛异常`() {
        assertTrue("截断 JSON 不应崩溃", RecordCodec.decodeStrings("[\"甲\",").isEmpty())
        assertTrue("空 JSON 数组应解码为空列表", RecordCodec.decodeStrings("[]").isEmpty())
    }
}
