package com.afterow.sanyaoyi

import android.content.Context
import android.os.Looper
import android.widget.EditText
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.NoteStore
import com.google.android.material.tabs.TabLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** 断事笔记：保存后当前页可见，并进入「我的笔记」索引 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class BaziNoteTest {

    @Test
    fun `编辑历史笔记只覆盖原条目，不新增`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NoteStore.prefs(context)
        prefs.edit().clear().apply()
        val time = LocalDateTime.of(2026, 12, 12, 12, 27)
        NoteStore.write(prefs, time, mutableListOf("丙午年 冬月 甲子日" to "原本的记录"))

        val activity = Robolectric.buildActivity(
            BaziActivity::class.java, BaziActivity.createIntent(context, time, "男")
        ).setup().get()
        activity.findViewById<TabLayout>(R.id.tabs).getTabAt(3)?.select()
        shadowOf(Looper.getMainLooper()).idle()

        val input = activity.findViewById<EditText>(R.id.noteInput)
        input.setText("改过的记录")
        val save = activity.findViewById<android.view.View>(R.id.noteSaveButton)
        // 直接走编辑态：点历史行的「编辑」按钮
        val list = activity.findViewById<LinearLayout>(R.id.noteList)
        val row = (0 until list.childCount).map { list.getChildAt(it) }
            .filterIsInstance<LinearLayout>().first()
        val editButton = (0 until row.childCount).map { row.getChildAt(it) }
            .filterIsInstance<android.widget.TextView>().first { it.text == "编辑" }
        editButton.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        input.setText("改过的记录")
        save.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val entries = NoteStore.entries(prefs, time)
        assertEquals("编辑不应新增条目", 1, entries.size)
        assertEquals("改过的记录", entries.first().second)
    }

    @Test
    fun `改出生时间后笔记跟着走`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NoteStore.prefs(context)
        prefs.edit().clear().apply()
        val from = LocalDateTime.of(2026, 12, 12, 12, 27)
        val to = LocalDateTime.of(2026, 12, 10, 8, 30)
        NoteStore.write(prefs, from, mutableListOf("丙午年 冬月 甲子日" to "旧内容"))

        NoteStore.move(prefs, from, to)

        assertEquals(0, NoteStore.entries(prefs, from).size)
        assertEquals(1, NoteStore.entries(prefs, to).size)
        assertEquals("旧内容", NoteStore.entries(prefs, to).first().second)
        assertEquals(listOf(to), NoteStore.charts(prefs))
    }

    @Test
    fun `保存后列表与索引都有记录`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NoteStore.prefs(context)
        prefs.edit().clear().apply()
        val time = LocalDateTime.of(2026, 12, 12, 12, 27)
        val intent = BaziActivity.createIntent(context, time, "男")
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        activity.findViewById<TabLayout>(R.id.tabs).getTabAt(3)?.select()
        shadowOf(Looper.getMainLooper()).idle()

        activity.findViewById<EditText>(R.id.noteInput).setText("年底这笔款能到账")
        activity.findViewById<android.view.View>(R.id.noteSaveButton).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val list = activity.findViewById<LinearLayout>(R.id.noteList)
        assertTrue("保存后列表应有内容", list.childCount > 0)

        val charts = NoteStore.charts(prefs)
        assertEquals(1, charts.size)
        assertEquals(time, charts.first())
        assertEquals(1, NoteStore.entries(prefs, time).size)

        val notes = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        val container = notes.findViewById<LinearLayout>(R.id.noteContainer)
        assertTrue("我的笔记应列出该排盘", container.childCount > 0)
    }

    @Test
    fun `笔记内容含换行与竖线时往返不损坏`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NoteStore.prefs(context)
        prefs.edit().clear().apply()
        val time = LocalDateTime.of(2026, 12, 12, 12, 27)
        val content = "第一行：年底这笔款能到账\n第二行：客户说|下周打款"

        NoteStore.write(prefs, time, mutableListOf("丙午年 冬月 甲子日" to content))

        val entries = NoteStore.entries(prefs, time)
        assertEquals("含换行的单条笔记不能被拆成多条", 1, entries.size)
        assertEquals(content, entries.first().second)
    }

    @Test
    fun `旧版竖线加 Base64 的笔记仍可读`() {
        // 旧格式：label + \u0001 + Base64(content)，单条不转义，升级后必须还能解出来
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NoteStore.prefs(context)
        prefs.edit().clear().apply()
        val time = LocalDateTime.of(2026, 12, 12, 12, 27)
        val content = "旧版本写下的记录，含换行\n和竖线|"
        val legacy = "丙午年 冬月 甲子日\u0001" +
            android.util.Base64.encodeToString(content.toByteArray(), android.util.Base64.NO_WRAP)
        prefs.edit().putString(NoteStore.key(time), legacy).apply()

        val entries = NoteStore.entries(prefs, time)
        assertEquals(1, entries.size)
        assertEquals("丙午年 冬月 甲子日", entries.first().first)
        assertEquals(content, entries.first().second)
    }

    @Test
    fun `同一分钟内的秒与纳秒归一为同一条笔记`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NoteStore.prefs(context)
        prefs.edit().clear().apply()
        val base = LocalDateTime.of(2026, 12, 12, 12, 27, 0)
        val withSeconds = LocalDateTime.of(2026, 12, 12, 12, 27, 58, 123_000_000)

        NoteStore.write(prefs, base, mutableListOf("标签" to "同一分钟的笔记"))

        assertEquals("key 应按分钟归一", NoteStore.key(base), NoteStore.key(withSeconds))
        assertTrue("带秒的时间应能取到该分钟笔记", NoteStore.hasNotes(prefs, withSeconds))
    }
}
