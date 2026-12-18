package com.afterow.sanyaoyi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.widgets.WheelView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 滚轮循环模式：setSelected 越界/负值取模，非循环模式钳制边界 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class WheelViewLoopTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Context>()

    private val items = (0..59).map { "%02d".format(it) }  // 分：0..59

    @Test
    fun `循环模式选中越界与负值取模`() {
        val w = WheelView(ctx()).apply { loop = true; setItems(items, 0) }
        w.setSelected(60)
        assertEquals(0, w.getSelected())
        w.setSelected(-1)
        assertEquals(59, w.getSelected())
        w.setSelected(119)
        assertEquals(59, w.getSelected())
        w.setSelected(-61)
        assertEquals(59, w.getSelected())
    }

    @Test
    fun `非循环模式选中钳制在边界`() {
        val w = WheelView(ctx()).apply { loop = false; setItems(items, 0) }
        w.setSelected(60)
        assertEquals(59, w.getSelected())
        w.setSelected(-1)
        assertEquals(0, w.getSelected())
    }

    @Test
    fun `循环模式 setItems 越界下标取模`() {
        val w = WheelView(ctx()).apply { loop = true }
        w.setItems(items, 60)
        assertEquals(0, w.getSelected())
        w.setItems(items, -1)
        assertEquals(59, w.getSelected())
    }
}
