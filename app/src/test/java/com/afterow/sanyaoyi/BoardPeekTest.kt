package com.afterow.sanyaoyi

import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.pageFrag.Page3Fragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDateTime

/**
 * 九爻盘的两个新交互：按住某位出释义、双击/捏合换盘。
 *
 * 手势判定在 Activity 顶层（DivinationBoardGesture），这里直接驱动它依赖的两个入口
 * ——「屏幕坐标命中哪一位」与「方框↔圆盘互换」，避免在 Robolectric 里拼多指事件序列。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class, qualifiers = "w411dp-h914dp-xxhdpi")
class BoardPeekTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** 本类开过的页面：测试结束统一收掉，别把带挂起 traversal 的窗口留给 GC */
    private val opened = mutableListOf<DivinationActivity>()

    /** 排一张固定卦（564 · 巽坎震）并切到九爻页 */
    private fun openJiuyao(): DivinationActivity {
        val intent = DivinationActivity.createIntent(
            context,
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            dateTime = LocalDateTime.of(2026, 12, 13, 9, 17),
            // 固定排 564 · 巽坎震，让释义内容可逐条核对（不依赖兜底推出来的卦）
            jiuyaoCodes = listOf(5, 6, 4)
        )
        val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
        opened += activity
        val vp = activity.findViewById<ViewPager2>(R.id.viewPager)
        vp.setCurrentItem(1, false)
        layout(activity)
        return activity
    }

    @After
    fun closePages() {
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        opened.forEach { runCatching { it.finish() } }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        opened.clear()
    }

    private fun layout(activity: DivinationActivity) {
        val decor = activity.window.decorView
        val metrics = activity.resources.displayMetrics
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun page3(activity: DivinationActivity): Page3Fragment {
        val vp = activity.findViewById<ViewPager2>(R.id.viewPager)
        val adapter = vp.adapter as ViewPagerAdapter
        return adapter.createFragment(1) as Page3Fragment
    }

    /** 方框盘：每个格子的中心都应命中自己的洛书数 */
    @Test
    fun `方框九宫命中测试逐格正确`() {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        val activity = openJiuyao()
        val page = page3(activity)

        val ids = mapOf(
            4 to R.id.cell4, 9 to R.id.cell9, 2 to R.id.cell2,
            3 to R.id.cell3, 5 to R.id.cell5, 7 to R.id.cell7,
            8 to R.id.cell8, 1 to R.id.cell1, 6 to R.id.cell6
        )
        val loc = IntArray(2)
        ids.forEach { (number, id) ->
            val cell = activity.findViewById<View>(id)
            assertTrue("格子 $id 应有尺寸", cell.width > 0 && cell.height > 0)
            cell.getLocationOnScreen(loc)
            val hit = page.cellNumberAtScreen(
                loc[0] + cell.width / 2f,
                loc[1] + cell.height / 2f
            )
            assertEquals("格子 $number 中心应命中自身", number, hit)
        }
    }

    /** 按住某位 → 浮层出现且标题/判词取自九爻数据；抬手收起 */
    @Test
    fun `按住天九弹出释义并抬手收起`() {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        val activity = openJiuyao()
        val page = page3(activity)

        val cell = activity.findViewById<View>(R.id.cell9)
        val loc = IntArray(2)
        cell.getLocationOnScreen(loc)
        val cx = loc[0] + cell.width / 2f
        val cy = loc[1] + cell.height / 2f

        assertTrue("按住天九应命中", page.peekAtScreen(cx, cy))
        assertTrue("释义卡应挂出", activity.peekOverlay.isShowing)
        assertTrue("方框格应带按压高亮", cell.foreground != null)

        page.hidePeek()
        assertFalse("抬手后释义卡应移除", activity.peekOverlay.isShowing)
        assertEquals("抬手后应清掉高亮", null, cell.foreground)
    }

    /** 释义内容与盘面同源：天九得权、被运与利所克 */
    @Test
    fun `释义行取自九爻数据`() {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        val activity = openJiuyao()
        val page = page3(activity)

        val cell = activity.findViewById<View>(R.id.cell9)
        val loc = IntArray(2)
        cell.getLocationOnScreen(loc)
        page.peekAtScreen(loc[0] + cell.width / 2f, loc[1] + cell.height / 2f)

        val card = activity.findViewById<View>(android.R.id.content)
        val texts = mutableListOf<String>()
        fun collect(v: View) {
            if (v is android.widget.TextView) texts.add(v.text.toString())
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) collect(v.getChildAt(i))
            }
        }
        collect(card)
        val pos9 = com.afterow.sanyaoyi.utils.NineYaoCalculator.chart(listOf(5, 6, 4))!!
            .positions.first { it.number == 9 }
        assertTrue("应出现天九标题：$texts", texts.any { it.contains("天九 · 权") })
        assertTrue("应出现判词 ${pos9.resultText()}：$texts", texts.any { it == pos9.resultText() })
        assertTrue("应出现克关系 ${pos9.keText()}克：$texts", texts.any { it == pos9.keText() + "克" })
        assertTrue("应出现三才：$texts", texts.any { it.startsWith("天位") })
    }

    /** 双击/捏合落到同一个入口：换盘后偏好与可见性一起变，再换回来 */
    @Test
    fun `换盘同时改偏好与可见性`() {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        val activity = openJiuyao()
        val page = page3(activity)

        val box = activity.findViewById<View>(R.id.jiuyaoBox)
        val wheel = activity.findViewById<View>(R.id.jiuyaoWheel)
        assertEquals(View.VISIBLE, box.visibility)
        assertEquals(View.GONE, wheel.visibility)

        page.toggleBoardStyle()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue("应写回圆形样式", com.afterow.sanyaoyi.paipan.PaipanPrefs.jiuyaoWheel(context))
        assertEquals("圆形盘应可见", View.VISIBLE, wheel.visibility)
        assertNotEquals("方框盘不该仍与圆盘同时可见", View.VISIBLE, box.visibility)

        page.toggleBoardStyle()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertFalse("应写回方框样式", com.afterow.sanyaoyi.paipan.PaipanPrefs.jiuyaoWheel(context))
        assertEquals(View.VISIBLE, box.visibility)
    }

    /** 圆盘：九个格心都要能命中，九爻列（下半）不抢命中 */
    @Test
    fun `圆盘命中测试逐格正确且不误触九爻列`() {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, true)
        try {
            val activity = openJiuyao()
            val page = page3(activity)
            val wheel = activity.findViewById<com.afterow.sanyaoyi.widgets.NineYaoWheelView>(R.id.jiuyaoWheel)
            assertTrue("圆盘应有尺寸", wheel.width > 0 && wheel.height > 0)

            // SPOT 里各格的相对坐标，与绘制同一套（x 向右、y 向下，单位为半径）
            val spots = mapOf(
                9 to (0f to -0.52f), 1 to (0f to 0.52f),
                3 to (-0.52f to 0f), 7 to (0.52f to 0f),
                4 to (-0.52f to -0.52f), 2 to (0.52f to -0.52f),
                8 to (-0.52f to 0.52f), 6 to (0.52f to 0.52f),
                5 to (0f to 0f)
            )
            val density = activity.resources.displayMetrics.density
            val side = kotlin.math.min(wheel.width.toFloat(), 340f * density)
            val radius = side / 2f - 8f * density
            val loc = IntArray(2)
            wheel.getLocationOnScreen(loc)
            spots.forEach { (number, spot) ->
                val x = loc[0] + wheel.width / 2f + spot.first * radius
                val y = loc[1] + side / 2f + spot.second * radius
                assertEquals("圆盘格心 $number 应命中自身", number, page.cellNumberAtScreen(x, y))
            }

            // 圆盘下方是九爻列，按住文字不该弹释义
            assertEquals(
                "九爻列不应命中",
                null,
                page.cellNumberAtScreen(loc[0] + wheel.width / 2f, loc[1] + side + 20f * density)
            )
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        }
    }
}
