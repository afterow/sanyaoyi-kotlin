package com.afterow.sanyaoyi

import android.os.Looper
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 指定排盘的九爻三才卦序选择测试：
 * - 三个经卦可点击循环切换先天序 1-8；
 * - 排盘时把当前三才卦序传给排盘页（供页面三使用）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelectActivityTest {

    private fun startSelect(): SelectActivity =
        Robolectric.buildActivity(SelectActivity::class.java).setup().get()

    @Test
    fun `三卦选择器默认显示先天序123且可循环切换`() {
        val activity = startSelect()
        val upper = activity.findViewById<TextView>(R.id.guaUpper)
        val middle = activity.findViewById<TextView>(R.id.guaMiddle)
        val lower = activity.findViewById<TextView>(R.id.guaLower)

        assertEquals("乾(1)", upper.text.toString())
        assertEquals("兑(2)", middle.text.toString())
        assertEquals("离(3)", lower.text.toString())

        // 点击上卦：1 → 2 → ... → 8 → 1
        upper.performClick()
        assertEquals("兑(2)", upper.text.toString())
        repeat(7) { upper.performClick() }
        assertEquals("乾(1)", upper.text.toString())
    }

    @Test
    fun `开始排盘把当前三才卦序传给排盘页`() {
        val activity = startSelect()
        // 上卦点两次：1 → 3（离）；中卦点一次：2 → 3（离）；下卦默认 3
        repeat(2) { activity.findViewById<TextView>(R.id.guaUpper).performClick() }
        activity.findViewById<TextView>(R.id.guaMiddle).performClick()

        activity.findViewById<android.widget.Button>(R.id.anl1).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals("3,3,3", started.getStringExtra(DivinationActivity.EXTRA_JIUYAO_CODES))
    }
}
