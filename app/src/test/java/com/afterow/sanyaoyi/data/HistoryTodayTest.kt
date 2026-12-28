package com.afterow.sanyaoyi.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「历史上的今天」的数据层：解析边界 + 内置资产完整性。
 *
 * 资产是离线打包的，格式错了不会在运行时立刻发现，所以这里抽查全年 364 天的形状：
 * 天数、每天条数、年份、正文里不该有的脏串。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryTodayTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // ---------------- 解析 ----------------

    @Test
    fun 按年月日取键() {
        assertEquals("12-28", HistoryToday.key(12, 28))
        assertEquals("01-01", HistoryToday.key(1, 1))
        assertEquals("02-29", HistoryToday.key(2, 29))
    }

    @Test
    fun 解析出每天的条目并按年份倒序() {
        val json = """{"12-28":[{"y":1929,"t":"古田会议召开","c":1},{"y":1985,"t":"颁发首批专利证书","c":1}]}"""
        val day = HistoryToday.parse(json)["12-28"]
        assertNotNull(day)
        assertEquals(2, day!!.events.size)
        assertEquals(1985, day.events.first().year)
        assertEquals(1929, day.events.last().year)
    }

    @Test
    fun 中国与世界分成两组() {
        val json = """{"06-01":[{"y":1980,"t":"中国事件甲","c":1},{"y":1990,"t":"世界事件乙","c":0}]}"""
        val day = HistoryToday.parse(json)["06-01"]!!
        assertEquals(1, day.china.size)
        assertEquals(1, day.world.size)
        assertEquals("中国事件甲", day.china.first().text)
    }

    @Test
    fun 脏条目被丢弃() {
        val json = """{"01-01":[
            {"y":0,"t":"没有年份","c":1},
            {"y":-4713,"t":"公元前条目","c":0},
            {"y":1999,"t":"","c":1},
            {"y":1999,"t":"正常条目","c":1}
        ]}"""
        val day = HistoryToday.parse(json)["01-01"]!!
        assertEquals(1, day.events.size)
        assertEquals("正常条目", day.events.first().text)
    }

    @Test
    fun 坏键与坏文不炸掉整份数据() {
        val json = """{"13-01":[{"y":1999,"t":"月份越界","c":1}],"12":[{"y":1999,"t":"缺日","c":1}],
            "01-02":[{"y":1998,"t":"可用条目","c":1}]}"""
        val parsed = HistoryToday.parse(json)
        assertEquals(1, parsed.size)
        assertEquals(1, parsed["01-02"]!!.events.size)
    }

    @Test
    fun 空内容返回空表() {
        assertTrue(HistoryToday.parse("").isEmpty())
        assertTrue(HistoryToday.parse("not json").isEmpty())
    }

    @Test
    fun 没有收录的日子给空的一天() {
        val day = HistoryToday.of(context, 6, 6)
        assertTrue(day.isEmpty)
        assertTrue(day.china.isEmpty())
        assertTrue(day.world.isEmpty())
    }

    // ---------------- 内置资产 ----------------

    private val all: Map<String, HistoryDay> by lazy { HistoryToday.load(context) }

    @Test
    fun 资产覆盖全年几乎每一天() {
        assertTrue("天数过少：${all.size}", all.size >= 360)
        assertTrue(all.containsKey("12-28"))
        assertTrue(all.containsKey("01-01"))
        assertTrue(all.containsKey("02-29"))
    }

    @Test
    fun 每天至少四条且不超过上限() {
        all.forEach { (key, day) ->
            assertTrue("$key 只有 ${day.events.size} 条", day.events.size >= 4)
            assertTrue("$key 条数超出预期：${day.events.size}", day.events.size <= 16)
        }
    }

    @Test
    fun 年份都是公元后且正文无脏串() {
        all.forEach { (key, day) ->
            day.events.forEach { event ->
                assertTrue("$key 出现非正年份 ${event.year}", event.year > 0)
                assertTrue("$key 正文为空", event.text.isNotBlank())
                assertTrue("$key 残留脏串：${event.text.take(20)}", !event.text.contains("<nil>"))
                assertTrue("$key 残留模板串", !event.text.contains("\${{"))
            }
        }
    }

    @Test
    fun 每天都按年份倒序() {
        all.forEach { (key, day) ->
            val years = day.events.map { it.year }
            assertEquals("$key 未按年份倒序", years.sortedDescending(), years)
        }
    }

    @Test
    fun 中国与世界的分组加起来等于全部() {
        all.forEach { (_, day) ->
            assertEquals(day.events.size, day.china.size + day.world.size)
        }
    }

    @Test
    fun 总量在合理区间() {
        val total = all.values.sumOf { it.events.size }
        assertTrue("事件总量过少：$total", total >= 3000)
        assertTrue("事件总量异常：$total", total <= 6000)
    }
}
