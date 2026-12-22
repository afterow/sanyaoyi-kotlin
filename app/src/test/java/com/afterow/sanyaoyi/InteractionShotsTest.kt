package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.pageFrag.Page3Fragment
import com.afterow.sanyaoyi.pageFrag.Page4Fragment
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import org.junit.After
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * 本轮三个新交互的样张：抚盘释义（方框 / 圆盘）与长按应验面板。
 *
 * 释义卡挂在 Activity 的 content 上，所以截 decorView 就能把它一起取下来，
 * 不必为截图改动生产代码的显示路径。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = SanyaoApp::class, qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class InteractionShotsTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** 本类开过的页面：测试结束统一收掉，别把带挂起 traversal 的窗口留给 GC */
    private val opened = mutableListOf<android.app.Activity>()
    private val widthPx = 1233
    private val heightPx = 2742

    private fun openJiuyao(wheel: Boolean): DivinationActivity {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, wheel)
        val intent = DivinationActivity.createIntent(
            context,
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            dateTime = LocalDateTime.of(2026, 12, 13, 9, 17),
            jiuyaoCodes = listOf(5, 6, 4)
        )
        val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
        opened += activity
        activity.findViewById<ViewPager2>(R.id.viewPager).setCurrentItem(1, false)
        layout(activity)
        return activity
    }

    @After
    fun closePages() {
        shadowOf(Looper.getMainLooper()).idle()
        opened.forEach { runCatching { it.finish() } }
        shadowOf(Looper.getMainLooper()).idle()
        opened.clear()
    }

    private fun layout(activity: android.app.Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, widthPx, heightPx)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun page3(activity: DivinationActivity): Page3Fragment =
        (activity.findViewById<ViewPager2>(R.id.viewPager).adapter as ViewPagerAdapter)
            .createFragment(1) as Page3Fragment

    /** 方框九宫：按住「天九」出释义卡 */
    @Test
    fun peekBox() {
        try {
            val activity = openJiuyao(wheel = false)
            val cell = activity.findViewById<View>(R.id.cell9)
            val loc = IntArray(2)
            cell.getLocationOnScreen(loc)
            page3(activity).peekAtScreen(loc[0] + cell.width / 2f, loc[1] + cell.height / 2f)
            layout(activity)
            shot(activity.window.decorView, "paipan_16_peek_box")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        }
    }

    /** 圆形洛书盘：按住「天九」出释义卡，同时验证圆盘布局没被卡片挤动 */
    @Test
    fun peekWheel() {
        try {
            val activity = openJiuyao(wheel = true)
            val wheel = activity.findViewById<View>(R.id.jiuyaoWheel)
            val loc = IntArray(2)
            wheel.getLocationOnScreen(loc)
            val density = activity.resources.displayMetrics.density
            val side = kotlin.math.min(wheel.width.toFloat(), 340f * density)
            val radius = side / 2f - 8f * density
            // 天九：圆盘最上格格心
            page3(activity).peekAtScreen(
                loc[0] + wheel.width / 2f,
                loc[1] + side / 2f - 0.52f * radius
            )
            layout(activity)
            shot(activity.window.decorView, "paipan_17_peek_wheel")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        }
    }

    /** 换盘形变：方框 → 圆盘的中途一帧，九位正从格心飞向圆盘格位 */
    @Test
    fun switchMorph() {
        try {
            val activity = openJiuyao(wheel = false)
            val page = page3(activity)
            // 定在 55% 这一帧：方框文字已退、爻象正飞向圆盘格位
            page.freezeMorphAt = 0.55f
            page.toggleBoardStyle()
            layout(activity)
            if (page.currentMorph == null) return
            shot(activity.window.decorView, "paipan_18_switch_morph")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(context, false)
        }
    }

    // ------------------------------------------------------------ 小成图：追卦 / 抚盘

    private fun openXiaocheng(wheel: Boolean): DivinationActivity {
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, wheel)
        val intent = DivinationActivity.createIntent(
            context,
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            dateTime = LocalDateTime.of(2026, 12, 13, 9, 17),
            xiaochengCodes = listOf(2, 7, 2, 6)
        )
        val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
        opened += activity
        activity.findViewById<ViewPager2>(R.id.viewPager).setCurrentItem(2, false)
        layout(activity)
        return activity
    }

    private fun page4(activity: DivinationActivity): Page4Fragment =
        (activity.findViewById<ViewPager2>(R.id.viewPager).adapter as ViewPagerAdapter)
            .createFragment(2) as Page4Fragment

    /** 方框九宫：中右7（离）追到上中9（离本宫），再从上中9追到上右2（坤本宫） */
    @Test
    fun chaseTrace() {
        try {
            val activity = openXiaocheng(wheel = false)
            val page = page4(activity)
            page.chase(7)
            page.chase(9)
            layout(activity)
            shot(activity.window.decorView, "xct_19_chase")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, false)
        }
    }

    /** 方框九宫：按住「中左3」出释义卡 */
    @Test
    fun chasePeek() {
        try {
            val activity = openXiaocheng(wheel = false)
            page4(activity).showPeek(3)
            layout(activity)
            shot(activity.window.decorView, "xct_20_peek")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, false)
        }
    }

    /** 圆形洛书盘：同一条追卦链，验证圆盘也能点能画线 */
    @Test
    fun chaseWheel() {
        try {
            val activity = openXiaocheng(wheel = true)
            val page = page4(activity)
            page.chase(7)
            page.chase(9)
            layout(activity)
            shot(activity.window.decorView, "xct_21_chase_wheel")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, false)
        }
    }

    /** 方框九宫：归藏第三步「四正归出上卦」，四正宫一并描边 */
    @Test
    fun guiCangUpper() {
        try {
            val activity = openXiaocheng(wheel = false)
            page4(activity).freezeGuiCangAt(2)
            layout(activity)
            shot(activity.window.decorView, "xct_22_guicang_upper")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, false)
        }
    }

    /** 方框九宫：归藏收尾「兑下艮上重为山泽损」，中宫描边 */
    @Test
    fun guiCangDone() {
        try {
            val activity = openXiaocheng(wheel = false)
            page4(activity).freezeGuiCangAt(6)
            layout(activity)
            shot(activity.window.decorView, "xct_23_guicang_done")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, false)
        }
    }

    /** 圆形洛书盘：归藏第四步「四隅本互上下」，圆盘改画高亮圈 */
    @Test
    fun guiCangWheel() {
        try {
            val activity = openXiaocheng(wheel = true)
            page4(activity).freezeGuiCangAt(3)
            layout(activity)
            shot(activity.window.decorView, "xct_24_guicang_wheel")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(context, false)
        }
    }

    /** 卦例列表：长按弹出的应验面板 */
    @Test
    fun verifyQuickSheet() {
        val dao = AppDatabase.get(context).recordDao()
        AppDatabase.ioExecutor.submit {
            AppDatabase.get(context).recordDao().deleteById(0)
            dao.insert(
                DivinationRecord(
                    createdAt = 1765500000000L,
                    source = RecordSource.TIME,
                    dateTime = "2026-12-16T12:27",
                    lines = "[1,0,0]", changingLines = "[1]", chart = "[]",
                    manGua = "震", bianGua = "兑",
                    question = "换工作的时机",
                    verification = Verification.PART
                )
            )
        }.get()

        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        activity.findViewById<View>(R.id.tabRecord).performClick()
        val list = activity.findViewById<RecyclerView>(R.id.recordList)
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idle()
            if ((list.adapter?.itemCount ?: 0) > 0) return@repeat
            Thread.sleep(50)
        }
        layout(activity)

        // 列表第一项是月份标题，真正挂了长按监听的是记录行；逐个子项试，命中即停
        val clicked = (0 until list.childCount).any { list.getChildAt(it).performLongClick() }
        shadowOf(Looper.getMainLooper()).idle()
        if (!clicked) return

        // 面板是独立窗口：先铺活动页，再把面板贴到屏幕底部，还原真机上的样子
        val dialogView = activity.verifySheet?.dialog?.window?.decorView ?: return
        dialogView.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST)
        )
        dialogView.layout(0, 0, widthPx, dialogView.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()

        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        activity.window.decorView.draw(canvas)
        // 半透明遮罩 + 底部面板，和真机弹层一致
        canvas.drawColor(0x66000000)
        canvas.save()
        canvas.translate(0f, (heightPx - dialogView.measuredHeight).toFloat())
        dialogView.draw(canvas)
        canvas.restore()
        Shots.write(bmp, "42_verify_quick_sheet")
    }

    private fun shot(view: View, name: String) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, widthPx, heightPx)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        Shots.write(bmp, name)
    }
}
