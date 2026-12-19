package com.afterow.sanyaoyi.widgets

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 自定义 View 无障碍标签回归：onDraw 绘制的卦象/时钟需提供可读描述 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessibilityLabelTest {

    @Test
    fun `卦象图生成逐爻阴阳与动爻描述`() {
        val view = HexagramGlyphView(ApplicationProvider.getApplicationContext())
        view.lines = listOf(1, 0, 1)   // 从下往上：阳阴阳
        view.changing = listOf(1)      // 中爻动
        val desc = view.contentDescription?.toString().orEmpty()
        assertTrue("应含初爻阳", desc.contains("初阳爻"))
        assertTrue("应含二爻阴", desc.contains("二阴爻"))
        assertTrue("应含三爻阳", desc.contains("三阳爻"))
        assertTrue("应标注动爻", desc.contains("动爻"))
        assertEquals(
            android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES,
            view.importantForAccessibility
        )
    }

    @Test
    fun `卦象图无爻时给出兜底描述`() {
        val view = HexagramGlyphView(ApplicationProvider.getApplicationContext())
        assertEquals("卦象", view.contentDescription?.toString())
    }

    @Test
    fun `双环时钟描述含当前时间`() {
        val view = DualRingClockView(ApplicationProvider.getApplicationContext())
        view.setTime(9, 17)
        val desc = view.contentDescription?.toString().orEmpty()
        assertTrue(desc.contains("9 点"))
        assertTrue(desc.contains("17 分"))
    }
}
