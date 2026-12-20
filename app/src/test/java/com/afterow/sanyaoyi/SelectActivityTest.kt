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
import com.afterow.sanyaoyi.widgets.HexagramGlyphView

/**
 * 指定排盘测试：
 * - 九爻三才卦序选择器可循环切换先天序 1-8；
 * - 手选卦象控件内部维护从下往上的 lines，排盘时直接传给引擎；
 * - 动爻按钮经 YaoOrder 边界函数映射为数据索引。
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

    /**
     * 回归：手选「艮」（上爻阳、中下为阴）传给排盘页的 lines 必须是 [0,0,1]（从下往上），
     * 而不是屏幕从上到下的 [1,0,0]（会被当成震）。这是「艮变坤显示成震变坤」的根因。
     * 现在控件内部统一维护数据方向，UI 层不再手工反转。
     */
    @Test
    fun `手选艮卦传给排盘页的爻序是从下往上的001`() {
        val activity = startSelect()
        // 初始三爻均为阴（从下往上 [0,0,0]）。翻转数据索引 2（上爻）→ 阳：[0,0,1] = 艮
        activity.findViewById<HexagramGlyphView>(R.id.yaoGlyph).toggleLine(2)

        activity.findViewById<android.widget.Button>(R.id.anl1).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        // 从下往上应为 [初爻阴, 中爻阴, 上爻阳] = 0,0,1
        assertEquals("0,0,1", started.getStringExtra(DivinationActivity.EXTRA_LIST_DATA))
    }

    /**
     * 回归：动爻按钮最上（dongyao1）经边界函数映射为数据索引 2（上爻），
     * 最下（dongyao3）映射为 0（初爻）。
     */
    @Test
    fun `动爻按钮上下映射与从下往上约定一致`() {
        val activity = startSelect()
        // 点最上动爻按钮 dongyao1 与最下 dongyao3
        activity.findViewById<android.widget.Button>(R.id.dongyao1).performClick()
        activity.findViewById<android.widget.Button>(R.id.dongyao3).performClick()

        activity.findViewById<android.widget.Button>(R.id.anl1).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        // 集合顺序即点击顺序：2（上爻）, 0（初爻）
        assertEquals("2,0", started.getStringExtra(DivinationActivity.EXTRA_YAOBIAN_LIST))
    }
}
