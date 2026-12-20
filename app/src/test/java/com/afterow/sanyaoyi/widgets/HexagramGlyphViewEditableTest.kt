package com.afterow.sanyaoyi.widgets

import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 可点击卦象控件测试：锁定「屏幕从上往下点击 → 翻转正确数据索引」的方向转换。
 * 这是 B 方案「UI 层不再手动反转」的核心防线。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HexagramGlyphViewEditableTest {

    private fun newView(): HexagramGlyphView =
        HexagramGlyphView(ApplicationProvider.getApplicationContext()).apply {
            // 真实 measure/layout，否则 height=0 导致行高计算异常
            layout(0, 0, 300, 300)
        }

    private fun clickRow(view: HexagramGlyphView, screenRow: Int, lineCount: Int) {
        val rowH = view.height.toFloat() / lineCount
        val y = rowH * screenRow + rowH / 2f
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 150f, y, 0)
        val up = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 150f, y, 0)
        view.dispatchTouchEvent(down)
        view.dispatchTouchEvent(up)
    }

    @Test
    fun `默认不可点击_不翻转爻`() {
        val view = newView()
        view.lines = listOf(0, 0, 0)
        assertFalse(view.editable)
        clickRow(view, 0, 3)
        assertEquals(listOf(0, 0, 0), view.lines)
    }

    @Test
    fun `点击最上行翻转数据索引2上爻`() {
        val view = newView()
        view.lines = listOf(0, 0, 0)
        view.editable = true
        val got = mutableListOf<Int>()
        view.onLineToggled = { got.add(it) }

        // 屏幕第 0 行（最上）→ 数据索引 2（上爻）
        clickRow(view, 0, 3)

        assertEquals(listOf(0, 0, 1), view.lines)
        assertEquals(listOf(2), got)
    }

    @Test
    fun `点击最下行翻转数据索引0初爻`() {
        val view = newView()
        view.lines = listOf(0, 0, 0)
        view.editable = true

        // 屏幕第 2 行（最下）→ 数据索引 0（初爻）
        clickRow(view, 2, 3)

        assertEquals(listOf(1, 0, 0), view.lines)
    }

    @Test
    fun `editable开启后控件可点击可聚焦`() {
        val view = newView()
        view.lines = listOf(0, 0, 0)
        view.editable = true
        assertTrue(view.isClickable)
        assertTrue(view.isFocusable)
    }
}
