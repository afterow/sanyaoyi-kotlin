package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.experimental.categories.Category
import com.afterow.sanyaoyi.testing.ScreenshotTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class RenderScreensTest {

    private val widthPx = 1233
    private val heightPx = 2742

    @Before
    fun syncBaziCompute() {
        // 排盘计算已迁到后台 dispatcher；测试注入主线程同步执行，保证截图稳定
        BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
    }

    @After
    fun resetBaziCompute() {
        BaziViewModel.testComputeDispatcher = null
    }

    private fun scrollTop(activity: androidx.appcompat.app.AppCompatActivity) {
        val decor = activity.window.decorView
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        findScroll(decor)?.scrollTo(0, 0)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun scrollBottom(activity: androidx.appcompat.app.AppCompatActivity) {
        val decor = activity.window.decorView
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val sv = findScroll(decor) ?: return
        val child = sv.getChildAt(0)
        sv.scrollTo(0, (child.height - sv.height).coerceAtLeast(0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun scrollToView(activity: androidx.appcompat.app.AppCompatActivity, target: View) {
        val decor = activity.window.decorView
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val sv = findScroll(decor) ?: return
        var top = 0
        var node: View? = target
        while (node != null && node !== sv) {
            top += node.top
            node = node.parent as? View
        }
        sv.scrollTo(0, (top - 120).coerceAtLeast(0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /**
     * 第 2 页九爻盘面（jiuyaoGrid）在屏幕中的中心坐标。
     * 生产代码只在该区域内、纵向滑动才弹出记录，故测试必须先切到第 2 页并定位九宫容器。
     */
    private fun jiuyaoGridCenterInWindow(activity: com.afterow.sanyaoyi.DivinationActivity): FloatArray {
        val vp = activity.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPager)
        vp.setCurrentItem(1, false)
        shadowOf(Looper.getMainLooper()).idle()
        val grid = activity.findViewById<View>(R.id.jiuyaoGrid)
        if (grid == null || grid.width == 0 || grid.height == 0) {
            val target = grid ?: vp
            target.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
            )
            target.layout(0, 0, target.measuredWidth, target.measuredHeight)
        }
        val loc = IntArray(2)
        grid.getLocationOnScreen(loc)
        return floatArrayOf(loc[0] + grid.width / 2f, loc[1] + grid.height / 2f)
    }

    /** ViewPager 中心坐标，用于构造「非九爻盘面」的负向手势 */
    private fun viewPagerCenterInWindow(activity: com.afterow.sanyaoyi.DivinationActivity): FloatArray {
        val vp = activity.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPager)
        if (vp.width == 0 || vp.height == 0) {
            vp.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
            )
            vp.layout(0, 0, vp.measuredWidth, vp.measuredHeight)
        }
        val loc = IntArray(2)
        vp.getLocationOnScreen(loc)
        return floatArrayOf(loc[0] + vp.width / 2f, loc[1] + vp.height / 2f)
    }

    private fun dispatchMotion(activity: com.afterow.sanyaoyi.DivinationActivity, action: Int, x: Float, y: Float) {
        val now = android.os.SystemClock.uptimeMillis()
        val ev = android.view.MotionEvent.obtain(now, now, action, x, y, 0)
        // 显式设置屏幕坐标，确保 rawX/rawY 与 x/y 一致（与真机一致）
        ev.setLocation(x, y)
        activity.dispatchTouchEvent(ev)
        ev.recycle()
    }

    /** 模拟在第 2 页九爻盘中宫格内纵向滑动：走 Activity.dispatchTouchEvent 真实事件路径 */
    private fun swipeOnJiuyaoGrid(activity: com.afterow.sanyaoyi.DivinationActivity, upward: Boolean = true) {
        val (x, y) = jiuyaoGridCenterInWindow(activity)
        // DOWN 必须落在中宫格内（中心 1/3 区域），故从中心起手；MOVE 200px 越过 48dp 阈值
        val toY = if (upward) y - 200f else y + 200f
        dispatchMotion(activity, android.view.MotionEvent.ACTION_DOWN, x, y)
        dispatchMotion(activity, android.view.MotionEvent.ACTION_MOVE, x, toY)
        dispatchMotion(activity, android.view.MotionEvent.ACTION_UP, x, toY)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** 辅助：关闭最近弹出的记录浮窗，便于下一轮手势断言 */
    private fun dismissLatestDialog() {
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /**
     * 三个卦页面均可在「中宫」区域纵向滑动唤出记录；点击/长按/横滑不触发。
     * 页面 1 十二宫盘取盘面中心，页面 2/3 九宫盘取中宫格。
     */
    @Test
    fun recordGestureOnAllPagesCenterVerticalSwipe() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val draw = com.afterow.sanyaoyi.utils.RandomDivination.cast().first
        val intent = com.afterow.sanyaoyi.DivinationActivity.createIntent(
            context, draw.lines, listOf(draw.changingLine),
            java.time.LocalDateTime.of(2026, 12, 13, 9, 17),
            jiuyaoCodes = listOf(7, 3, 5)
        )
        val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.DivinationActivity::class.java, intent)
            .setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        fun dialogShowing(): Boolean =
            org.robolectric.shadows.ShadowDialog.getLatestDialog()?.isShowing == true

        fun swipeAt(x: Float, y: Float, upward: Boolean = true) {
            // DOWN 落在中宫中心，MOVE 200px 越过阈值
            val toY = if (upward) y - 200f else y + 200f
            dispatchMotion(activity, android.view.MotionEvent.ACTION_DOWN, x, y)
            dispatchMotion(activity, android.view.MotionEvent.ACTION_MOVE, x, toY)
            dispatchMotion(activity, android.view.MotionEvent.ACTION_UP, x, toY)
            shadowOf(Looper.getMainLooper()).idle()
        }

        val vp = activity.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPager)

        // 页面 1：盘面中心纵滑 → 应弹出
        vp.setCurrentItem(0, false)
        shadowOf(Looper.getMainLooper()).idle()
        val (x1, y1) = viewPagerCenterInWindow(activity)
        swipeAt(x1, y1)
        org.junit.Assert.assertTrue("第 1 页中宫纵滑应弹出记录", dialogShowing())
        dismissLatestDialog()

        // 页面 2：九爻中宫点击（无位移）→ 不弹出
        vp.setCurrentItem(1, false)
        shadowOf(Looper.getMainLooper()).idle()
        val (x, y) = jiuyaoGridCenterInWindow(activity)
        dispatchMotion(activity, android.view.MotionEvent.ACTION_DOWN, x, y)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1000))
        dispatchMotion(activity, android.view.MotionEvent.ACTION_UP, x, y)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertFalse("九爻中宫点击/长按不应弹出记录", dialogShowing())

        // 页面 2：九爻中宫横滑 → 不弹出
        dispatchMotion(activity, android.view.MotionEvent.ACTION_DOWN, x, y)
        dispatchMotion(activity, android.view.MotionEvent.ACTION_MOVE, x + 200f, y)
        dispatchMotion(activity, android.view.MotionEvent.ACTION_UP, x + 200f, y)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertFalse("九爻中宫横滑不应弹出记录", dialogShowing())

        // 页面 2：九爻中宫纵滑 → 应弹出
        swipeOnJiuyaoGrid(activity)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertTrue("九爻中宫纵滑应弹出记录", dialogShowing())
        dismissLatestDialog()

        // 页面 3：小成图中宫纵滑 → 应弹出
        vp.setCurrentItem(2, false)
        shadowOf(Looper.getMainLooper()).idle()
        val xct = activity.findViewById<View>(R.id.xct5)
        if (xct != null && (xct.width == 0 || xct.height == 0)) {
            xct.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
            )
            xct.layout(0, 0, xct.measuredWidth, xct.measuredHeight)
        }
        val xctLoc = IntArray(2)
        (xct ?: activity.findViewById(R.id.xctGrid)).getLocationOnScreen(xctLoc)
        val x4 = xctLoc[0] + (xct?.width ?: widthPx) / 2f
        val y4 = xctLoc[1] + (xct?.height ?: 600) / 2f
        swipeAt(x4, y4)
        org.junit.Assert.assertTrue("第 3 页中宫纵滑应弹出记录", dialogShowing())
        dismissLatestDialog()
    }

    private fun findText(view: View, text: String): View? {
        if (view is android.widget.TextView && view.text?.contains(text) == true) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) findText(view.getChildAt(i), text)?.let { return it }
        }
        return null
    }

    private fun shot(view: View, name: String) {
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
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        runCatching {
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("saved ${File(dir, "$name.png").absolutePath}")
        }.onFailure { println("截图写入失败：${it.message}") }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun recordDetailNight() {
        val intent = RecordDetailActivity.createNewIntent(
            ApplicationProvider.getApplicationContext(),
            listOf(2, 7, 5),
            listOf(1),
            LocalDateTime.of(2026, 12, 12, 12, 27),
            "TIME"
        )
        val activity = Robolectric.buildActivity(RecordDetailActivity::class.java, intent).setup().get()
        activity.findViewById<android.widget.EditText>(R.id.questionInput)
            .setText("下月的项目能顺利上线吗")
        shot(activity.window.decorView, "01_record_detail_night")
    }

    @Test
    fun recordDetail() {
        val intent = RecordDetailActivity.createNewIntent(
            ApplicationProvider.getApplicationContext(),
            listOf(2, 7, 5),
            listOf(1),
            LocalDateTime.of(2026, 12, 12, 12, 27),
            "TIME"
        )
        val activity = Robolectric.buildActivity(RecordDetailActivity::class.java, intent)
            .setup().get()
        activity.findViewById<android.widget.EditText>(R.id.questionInput)
            .setText("下月的项目能顺利上线吗")
        shot(activity.window.decorView, "01_record_detail")
    }

    @Test
    fun bazi() {
        val intent = BaziActivity.createIntent(
            ApplicationProvider.getApplicationContext(),
            LocalDateTime.of(2026, 12, 12, 12, 27, 36)
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent)
            .setup().get()
        scrollTop(activity)
        shot(activity.window.decorView, "02_bazi")
        shot(activity.window.decorView, "16_bazi_shensha_all")
        val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
        tabs.getTabAt(2)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<android.view.View>(R.id.tabs).rootView
        scrollTop(activity)
        shot(activity.window.decorView, "05_bazi_detail")
        // 细盘神煞展开
        findText(activity.window.decorView, "神煞 ▾")?.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "18_bazi_detail_shensha_all")
        findText(activity.window.decorView, "神煞 ▴")?.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        tabs.getTabAt(0)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "06_bazi_info")
        scrollBottom(activity)
        shot(activity.window.decorView, "09_bazi_wuxing")
        tabs.getTabAt(1)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollToView(activity, activity.findViewById(R.id.fortuneSection))
        shot(activity.window.decorView, "10_bazi_fortune")
        scrollTop(activity)
        activity.findViewById<android.view.View>(R.id.fetalToggle).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "26_bazi_tms")
        activity.findViewById<android.view.View>(R.id.fetalToggle).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        // 顶栏「⋯」更多菜单：换太极点 / 编辑出生时间 / 分享
        BaziActivity::class.java.getDeclaredMethod("showMoreMenu")
            .apply { isAccessible = true }
            .invoke(activity)
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.let {
            shot(it, "30_bazi_more")
        }
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        shadowOf(Looper.getMainLooper()).idle()

        // 换太极点：走「⋯」菜单里的入口，进入挑选态
        // 状态已上移到 BaziViewModel，经 Activity.vm 反射设置其真实字段
        val vmForTest = BaziActivity::class.java.getDeclaredField("vm")
            .apply { isAccessible = true }.get(activity)
        vmForTest.javaClass.getDeclaredField("taijiPicking").apply { isAccessible = true }
            .set(vmForTest, true)
        BaziActivity::class.java.getDeclaredMethod("refreshTables")
            .apply { isAccessible = true }
            .invoke(activity)
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "27_bazi_pick")

        activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.monthList)
            .getChildAt(0)?.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        scrollToView(activity, activity.findViewById(R.id.fortuneSection))
        shot(activity.window.decorView, "15_bazi_day")

        scrollTop(activity)
        // 神煞说明卡片（问真同款版式）
        BaziActivity::class.java.getDeclaredMethod("showShenShaDialog", String::class.java)
            .apply { isAccessible = true }
            .invoke(activity, "国印贵人")
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.let {
            shot(it, "11_bazi_shensha")
        }
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
        // 十神说明卡片
        BaziActivity::class.java.getDeclaredMethod("showShiShenDialog", String::class.java)
            .apply { isAccessible = true }
            .invoke(activity, "七杀")
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.let {
            shot(it, "17_bazi_shishen")
        }
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
        // 换太极点：以年干立极，十神整盘重算（等价于点命盘上的年干）
        tabs.getTabAt(1)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        val vmForChart = BaziActivity::class.java.getDeclaredField("vm")
            .apply { isAccessible = true }.get(activity)
        val chart = vmForChart.javaClass.getDeclaredField("eightChar")
            .apply { isAccessible = true }.get(vmForChart) as com.tyme.eightchar.EightChar
        BaziActivity::class.java
            .getDeclaredMethod("pickStem", com.tyme.sixtycycle.HeavenStem::class.java)
            .apply { isAccessible = true }
            .invoke(activity, chart.year.heavenStem)
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "28_bazi_taiji_year")
        // 即时局：以当下时刻另排一张盘
        val instantIntent = BaziActivity.createIntent(
            ApplicationProvider.getApplicationContext(),
            LocalDateTime.of(2026, 12, 13, 9, 30),
            instant = true
        )
        val instant = Robolectric.buildActivity(BaziActivity::class.java, instantIntent)
            .setup().get()
        scrollTop(instant)
        shot(instant.window.decorView, "29_bazi_instant")
        tabs.getTabAt(1)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        tabs.getTabAt(3)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "07_bazi_note")
        activity.findViewById<android.widget.EditText>(R.id.noteInput)
            .setText("立春后接到新项目，进展顺利，应了正官之象。")
        activity.findViewById<android.view.View>(R.id.noteSaveButton).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "12_bazi_note_list")

        // 编辑历史笔记：输入框载入原文，保存按钮变「保存修改」
        val noteList = activity.findViewById<android.widget.LinearLayout>(R.id.noteList)
        val firstRow = (0 until noteList.childCount).map { noteList.getChildAt(it) }
            .filterIsInstance<android.widget.LinearLayout>().first()
        (0 until firstRow.childCount).map { firstRow.getChildAt(it) }
            .filterIsInstance<android.widget.TextView>().first { it.text == "编辑" }
            .performClick()
        shadowOf(Looper.getMainLooper()).idle()
        scrollBottom(activity)
        shot(activity.window.decorView, "35_bazi_note_edit")

        tabs.getTabAt(1)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        // 分享长图已外提为 BaziShareRenderer，测试直接驱动控制器
        activity.shareRenderer.share()
        shadowOf(Looper.getMainLooper()).idle()
        // 分享图每次用带时间戳的新文件名，取缓存目录里最新的那张
        val cache = activity.cacheDir.listFiles()
            ?.filter { it.name.startsWith("bazi_chart_") && it.name.endsWith(".png") }
            ?.maxByOrNull { it.lastModified() }
        val outDir = System.getProperty("screenshot.dir")?.let { java.io.File(it) }
        if (cache != null && outDir != null) {
            cache.copyTo(java.io.File(outDir, "13_bazi_share.png"), true)
        }
    }

    @Test
    fun baziInfoDay() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(2026, 12, 12, 12, 27, 36)
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
            .getTabAt(0)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "34_bazi_info_day")
    }

    @Test
    fun baziWithTrueSolar() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("bazi", android.content.Context.MODE_PRIVATE).edit()
            .putString("city", "清远")
            .putString("longitude", "113.06")
            .apply()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(2026, 12, 12, 12, 27, 36)
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
            .getTabAt(0)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "08_bazi_true_solar")
        context.getSharedPreferences("bazi", android.content.Context.MODE_PRIVATE).edit().clear().apply()
    }

    @Test
    fun home() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val header = activity.findViewById<android.view.View>(R.id.baziHeader)
        val row = activity.findViewById<android.view.View>(R.id.niangan).parent as android.view.View
        val shi = activity.findViewById<android.view.View>(R.id.shigan)
        println("header w=${header.width} row w=${row.width} rowX=${row.x} shiX=${shi.x} shiW=${shi.width} shiRight=${shi.x + shi.width}")
        shot(activity.window.decorView, "03_home")
        activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_profile
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "04_records")
        activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_school
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "23_school")
    }

    @Test
    fun divination() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val draw = com.afterow.sanyaoyi.utils.RandomDivination.cast().first
        val intent = com.afterow.sanyaoyi.DivinationActivity.createIntent(
            ctx,
            lines = draw.lines,
            changingLines = listOf(draw.changingLine),
            dateTime = java.time.LocalDateTime.of(2026, 12, 13, 9, 17)
        )
        val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.DivinationActivity::class.java, intent)
            .setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "24_divination")
    }

    @Test
    fun notes() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.afterow.sanyaoyi.data.NoteStore.prefs(context)
        prefs.edit().clear().apply()
        com.afterow.sanyaoyi.data.NoteStore.write(
            prefs, LocalDateTime.of(2026, 12, 12, 12, 27),
            mutableListOf(
                "2036年 立春 庚寅月 丙申日" to "开春后项目谈成，签约顺利，应验在正月下旬。",
                "2035年 大雪 戊子月 丙申日" to "换工作这件事拖到年底才有回音，先稳住手头的事。"
            )
        )
        com.afterow.sanyaoyi.data.NoteStore.write(
            prefs, LocalDateTime.of(1994, 5, 18, 9, 10),
            mutableListOf("2035年 小暑 癸未月 戊戌日" to "老宅动土，家里长辈身体需留意脾胃。")
        )
        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "14_notes")

        // 我的卦例分页：塞两条记录再截图
        com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit {
            val dao = com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao()
            repeat(2) { i ->
                dao.insert(
                    com.afterow.sanyaoyi.data.DivinationRecord(
                        createdAt = 1765500000000L + i,
                        source = com.afterow.sanyaoyi.data.RecordSource.TIME,
                        dateTime = "2026-12-1${2 + i}T12:27",
                        lines = if (i == 0) "[1,0,1]" else "[0,1,0]",
                        changingLines = if (i == 0) "[0]" else "[2]",
                        chart = "",
                        manGua = if (i == 0) "离" else "坎",
                        bianGua = if (i == 0) "艮" else "巽",
                        question = if (i == 0) "年底这笔款能不能到账" else "换工作的时机",
                        verification = if (i == 0) com.afterow.sanyaoyi.data.Verification.YES
                                       else com.afterow.sanyaoyi.data.Verification.PART
                    )
                )
            }
        }.get()
        activity.findViewById<android.view.View>(R.id.tabRecord).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(600)
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "15_case_records")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun caseNight() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.afterow.sanyaoyi.data.NoteStore.prefs(context)
        prefs.edit().clear().apply()
        com.afterow.sanyaoyi.data.NoteStore.write(
            prefs, LocalDateTime.of(2026, 12, 12, 12, 27),
            mutableListOf(
                "2036年 立春 庚寅月 丙申日" to "开春后项目谈成，签约顺利。",
                "2035年 大雪 戊子月 丙申日" to "换工作拖到年底才有回音。"
            )
        )
        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "36_case_night")

        // 夜间「我的卦例」：验证卦图暗色主题下仍可见
        com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit {
            val dao = com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao()
            dao.insert(
                com.afterow.sanyaoyi.data.DivinationRecord(
                    createdAt = 1765500000000L,
                    source = com.afterow.sanyaoyi.data.RecordSource.TIME,
                    dateTime = "2026-12-16T12:27",
                    lines = "[1,0,0]", changingLines = "[1]", chart = "[]",
                    manGua = "震", bianGua = "兑",
                    question = "换工作的时机",
                    verification = com.afterow.sanyaoyi.data.Verification.NO
                )
            )
        }.get()
        activity.findViewById<android.view.View>(R.id.tabRecord).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(600)
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "37_case_records_night")
    }

    private fun divinationAt(page: Int, name: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val draw = com.afterow.sanyaoyi.utils.RandomDivination.cast().first
        val intent = com.afterow.sanyaoyi.DivinationActivity.createIntent(
            ctx,
            lines = draw.lines,
            changingLines = listOf(draw.changingLine),
            dateTime = java.time.LocalDateTime.of(2026, 12, 13, 9, 17)
        )
        val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.DivinationActivity::class.java, intent)
            .setup().get()
        val vp = activity.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPager)
        vp.setCurrentItem(page, false)
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, widthPx, heightPx)
        shadowOf(Looper.getMainLooper()).idle()
        shot(decor, name)
    }

    @Test
    fun divination_jiuyao() = divinationAt(1, "24_divination_jiuyao")

    /** 九爻盘圆形样式：切到「圆形」后同一卦应排出洛书圆图 */
    @Test
    fun divination_jiuyao_wheel() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(ctx, true)
        try {
            divinationAt(1, "24_divination_jiuyao_wheel")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setJiuyaoWheel(ctx, false)
        }
    }

    @Test
    fun divination_xiaocheng() = divinationAt(2, "24_divination_xiaocheng")

    /** 小成图圆形样式：切到「圆形」后同一卦应排出洛书圆图 */
    @Test
    fun divination_xiaocheng_wheel() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(ctx, true)
        try {
            divinationAt(2, "24_divination_xiaocheng_wheel")
        } finally {
            com.afterow.sanyaoyi.paipan.PaipanPrefs.setXiaochengWheel(ctx, false)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun divination_night() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val draw = com.afterow.sanyaoyi.utils.RandomDivination.cast().first
        val intent = com.afterow.sanyaoyi.DivinationActivity.createIntent(
            ctx,
            lines = draw.lines,
            changingLines = listOf(draw.changingLine),
            dateTime = java.time.LocalDateTime.of(2026, 12, 13, 21, 40)
        )
        val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.DivinationActivity::class.java, intent)
            .setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "25_divination_dark")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun baziNight() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(2026, 12, 12, 12, 27, 36)
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
        tabs.getTabAt(1)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "31_bazi_night")

        tabs.getTabAt(0)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "32_bazi_night_info")

        tabs.getTabAt(2)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "33_bazi_night_detail")
    }

    @Test
    fun recordFromDivinationDialog() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val saveExecutor = Executors.newSingleThreadExecutor()
        com.afterow.sanyaoyi.DivinationActivity.testSaveDispatcher = saveExecutor.asCoroutineDispatcher()
        com.afterow.sanyaoyi.RecordEditorSheet.testSaveDispatcher = saveExecutor.asCoroutineDispatcher()
        com.afterow.sanyaoyi.RecordEditorSheet.clearAllDrafts(context)
        // 清空历史，保证断言稳定（Room 禁止主线程访问，切到后台线程）
        runBlocking(saveExecutor.asCoroutineDispatcher()) {
            com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao().let { dao ->
                dao.getAll().forEach { dao.deleteById(it.id) }
            }
        }

        val intent = com.afterow.sanyaoyi.DivinationActivity.createIntent(
            context,
            listOf(2, 7, 5),
            listOf(1),
            java.time.LocalDateTime.of(2026, 12, 12, 12, 27),
            com.afterow.sanyaoyi.data.RecordSource.TIME
        )
        val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.DivinationActivity::class.java, intent)
            .setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        // 分享只保留节气卡右上角箭头图标
        org.junit.Assert.assertNotNull("节气卡内应有分享图标", activity.findViewById<android.view.View>(R.id.cardShareButton))

        // 第 2 页九爻盘面内纵向滑动应弹出记录浮窗（而非内嵌面板/跳页）；节气卡不被压缩
        val hero = activity.findViewById<android.view.View>(R.id.scrollView1)
        val heroHeightBefore = hero.layoutParams.height
        swipeOnJiuyaoGrid(activity)
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("九爻盘面纵滑应弹出记录浮窗", dialog)
        org.junit.Assert.assertEquals("弹出浮窗不应跳转独立页", null,
            shadowOf(activity).nextStartedActivity?.component?.className)
        org.junit.Assert.assertEquals("节气卡高度不应被挤压", heroHeightBefore, hero.layoutParams.height)

        val sheetView = dialog!!.window!!.decorView
        org.junit.Assert.assertNotNull("浮窗应有标题「记录卦例」", findText(sheetView, "记录卦例"))
        org.junit.Assert.assertNotNull("浮窗应含应验结果选项", findText(sheetView, "应验结果"))
        org.junit.Assert.assertNotNull("浮窗应含应验时间", findText(sheetView, "应验时间"))
        val question = sheetView.findViewById<android.widget.EditText>(R.id.questionInput)!!
        val judgment = sheetView.findViewById<android.widget.EditText>(R.id.judgmentInput)!!
        val feedback = sheetView.findViewById<android.widget.EditText>(R.id.feedbackInput)!!
        question.setText("这次面试能否通过")
        judgment.setText("本卦得旺，面试顺利")
        feedback.setText("")
        // 选「应验」并回填所问/断语，验证草稿会连同应验状态一起保留
        sheetView.findViewById<android.view.View>(R.id.verifyYes).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        shot(sheetView, "26_divination_record_sheet")

        // 未保存直接关闭浮窗，再打开：输入状态应保留（草稿不丢）
        dialog.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
        swipeOnJiuyaoGrid(activity)
        shadowOf(Looper.getMainLooper()).idle()
        val reopened = org.robolectric.shadows.ShadowDialog.getLatestDialog()!!.window!!.decorView
        org.junit.Assert.assertEquals("关闭未保存后所问应回填", "这次面试能否通过",
            reopened.findViewById<android.widget.EditText>(R.id.questionInput).text.toString())
        org.junit.Assert.assertEquals("关闭未保存后断语应回填", "本卦得旺，面试顺利",
            reopened.findViewById<android.widget.EditText>(R.id.judgmentInput).text.toString())
        org.junit.Assert.assertEquals("关闭未保存后应验结果应回填", "✓ 应验",
            reopened.findViewById<android.widget.TextView>(R.id.verifyYes).text.toString())
        // 回到「重开后的浮窗」继续走保存流程
        val sheetView2 = reopened
        sheetView2.findViewById<android.widget.EditText>(R.id.feedbackInput).setText("")
        shadowOf(Looper.getMainLooper()).idle()

        // 点保存入库（浮窗内保存，不跳页），字段完整
        val qSaved = sheetView2.findViewById<android.widget.EditText>(R.id.questionInput)
        val jSaved = sheetView2.findViewById<android.widget.EditText>(R.id.judgmentInput)
        qSaved.setText("这次面试能否通过")
        jSaved.setText("本卦得旺，面试顺利")
        shadowOf(Looper.getMainLooper()).idle()
        sheetView2.findViewById<android.view.View>(R.id.saveButton)!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val records = runBlocking(saveExecutor.asCoroutineDispatcher()) {
            com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao().getAll()
        }
        org.junit.Assert.assertEquals("应写入一条卦例", 1, records.size)
        val rec = records.first()
        org.junit.Assert.assertEquals("所问之事", "这次面试能否通过", rec.question)
        org.junit.Assert.assertEquals("断语", "本卦得旺，面试顺利", rec.judgment)
        org.junit.Assert.assertEquals("反馈可留空", "", rec.feedback)
        org.junit.Assert.assertEquals("起卦方式", com.afterow.sanyaoyi.data.RecordSource.TIME, rec.source)
        org.junit.Assert.assertEquals(
            "三爻原始", listOf(2, 7, 5),
            com.afterow.sanyaoyi.data.RecordCodec.decodeInts(rec.lines)
        )

        // 再次在九爻盘面纵滑：浮窗载入同一条继续编辑，更新而非新增
        swipeOnJiuyaoGrid(activity)
        shadowOf(Looper.getMainLooper()).idle()
        // 等待浮窗异步 load（走 testSaveDispatcher）落地后再断言
        runBlocking(saveExecutor.asCoroutineDispatcher()) { kotlinx.coroutines.delay(1) }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idle()
        val dialog2 = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val sheet2 = dialog2!!.window!!.decorView
        org.junit.Assert.assertEquals("再次打开应载入已存所问", "这次面试能否通过",
            sheet2.findViewById<android.widget.EditText>(R.id.questionInput).text.toString())
        val judgment2 = sheet2.findViewById<android.widget.EditText>(R.id.judgmentInput)!!
        judgment2.setText("本卦得旺，面试顺利（事后补记：已通过）")
        sheet2.findViewById<android.view.View>(R.id.saveButton)!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val records2 = runBlocking(saveExecutor.asCoroutineDispatcher()) {
            com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao().getAll()
        }
        org.junit.Assert.assertEquals("再次保存应更新同一条，不新增", 1, records2.size)
        org.junit.Assert.assertEquals("断语应已更新", "本卦得旺，面试顺利（事后补记：已通过）", records2.first().judgment)

        // 下滑九爻盘面同样弹出浮窗（上下滑动均可触发）
        swipeOnJiuyaoGrid(activity, upward = false)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertNotNull("下滑九爻盘面应弹出记录浮窗",
            org.robolectric.shadows.ShadowDialog.getLatestDialog())
        com.afterow.sanyaoyi.DivinationActivity.testSaveDispatcher = null
        com.afterow.sanyaoyi.RecordEditorSheet.testSaveDispatcher = null
    }

    /** 宋代水墨分享图：用真实排盘数据渲染并落盘，核对内容来自 eightChar */
    @Test
    fun inkShareRealData() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(1996, 8, 1, 18, 0)
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val vm = activity.vm
        val dayStem = vm.baseStem
        val pillars = listOf(vm.eightChar.year, vm.eightChar.month, vm.eightChar.day, vm.eightChar.hour)
            .map { p ->
                val stemStar = dayStem.getTenStar(p.heavenStem).name
                val branchStar = p.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                    ?.let { dayStem.getTenStar(it).name } ?: ""
                com.afterow.sanyaoyi.utils.InkShareRenderer.Pillar(
                    p.heavenStem.name, p.earthBranch.name, stemStar, branchStar
                )
            }
        // 断言：干支来自真实 eightChar（四柱齐全）
        org.junit.Assert.assertEquals(4, pillars.size)
        org.junit.Assert.assertTrue(pillars.all { it.stem.isNotBlank() && it.branch.isNotBlank() })

        // 印章配置：写入自定义文字，渲染应读取该配置
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setSeals(context, "静观", "知命")
        org.junit.Assert.assertEquals("静观", com.afterow.sanyaoyi.paipan.PaipanPrefs.seal1(context))
        org.junit.Assert.assertEquals("知命", com.afterow.sanyaoyi.paipan.PaipanPrefs.seal2(context))

        val bg = com.afterow.sanyaoyi.utils.SolarTermBackground.res(vm.birthTermName())
        val bmp = com.afterow.sanyaoyi.utils.InkShareRenderer.render(
            context, pillars, bg,
            com.afterow.sanyaoyi.paipan.PaipanPrefs.seal1(context),
            com.afterow.sanyaoyi.paipan.PaipanPrefs.seal2(context)
        )
        org.junit.Assert.assertTrue(bmp.width > 0 && bmp.height > 0)

        val outDir = System.getProperty("screenshot.dir")?.let { File(it) }
        if (outDir != null) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, File(outDir, "36_ink_share.png").outputStream())
        }

        // 预览页：带真实数据启动，应出现「宋代水墨」切换；点击后 imageview 换成水墨图
        val fake = File(context.cacheDir, "preview_origin.png")
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fake.outputStream())
        val pillarsText = pillars.joinToString(";") { "${it.stem}|${it.branch}|${it.stemStar}|${it.branchStar}" }
        val pIntent = BaziSharePreviewActivity.createIntent(context, fake.absolutePath, pillarsText, vm.birthTermName())
        val preview = Robolectric.buildActivity(BaziSharePreviewActivity::class.java, pIntent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val inkTab = findText(preview.window.decorView, "宋代水墨")
        org.junit.Assert.assertNotNull("预览页应有「宋代水墨」切换", inkTab)
        inkTab!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        shot(preview.window.decorView, "37_ink_preview_page")
        org.junit.Assert.assertNotNull("切换后应有水墨 Bitmap", inkField(preview))
    }

    /** 印章配置页：截图并核对输入框回显已保存的偏好 */
    @Test
    fun sealSettingsPage() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setSeals(context, "静观", "知命")
        val intent = com.afterow.sanyaoyi.paipan.SealSettingsActivity.createIntent(context)
        val activity = Robolectric.buildActivity(
            com.afterow.sanyaoyi.paipan.SealSettingsActivity::class.java, intent
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val e1 = activity.findViewById<android.widget.EditText>(R.id.seal1Edit)
        val e2 = activity.findViewById<android.widget.EditText>(R.id.seal2Edit)
        org.junit.Assert.assertEquals("静观", e1.text.toString())
        org.junit.Assert.assertEquals("知命", e2.text.toString())
        shot(activity.window.decorView, "38_seal_settings_page")
    }

    /** 应验字段：数据库写入与读回，验证迁移后新列可用且状态正确 */
    @Test
    fun verificationRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dao = com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao()
        com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit {
            dao.getAll().forEach { dao.deleteById(it.id) }
        }.get()
        val id = com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit<Long> {
            dao.insert(
                com.afterow.sanyaoyi.data.DivinationRecord(
                    createdAt = System.currentTimeMillis(),
                    source = com.afterow.sanyaoyi.data.RecordSource.TIME,
                    dateTime = "2026-12-13T12:27",
                    lines = "[1,0,1]", changingLines = "[1]", chart = "[]",
                    manGua = "兑", bianGua = "巽",
                    question = "换工作的时机", judgment = "",
                    feedback = "收到 offer，薪资涨 30%",
                    verification = com.afterow.sanyaoyi.data.Verification.YES,
                    verifyDate = "2026-12-22"
                )
            )
        }.get()
        val loaded = com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit<com.afterow.sanyaoyi.data.DivinationRecord?> {
            dao.getById(id)
        }.get()
        org.junit.Assert.assertEquals(com.afterow.sanyaoyi.data.Verification.YES, loaded?.verification)
        org.junit.Assert.assertEquals("2026-12-22", loaded?.verifyDate)
        org.junit.Assert.assertEquals("收到 offer，薪资涨 30%", loaded?.feedback)
        // 默认状态应为待验证
        val fresh = com.afterow.sanyaoyi.data.DivinationRecord(
            createdAt = 0, source = "time", dateTime = "", lines = "",
            changingLines = "", chart = "", manGua = "", bianGua = ""
        )
        org.junit.Assert.assertEquals(com.afterow.sanyaoyi.data.Verification.PENDING, fresh.verification)
    }

    /** 应验反馈详情页：载入已应验卦例并截图，验证胶囊与日期回显 */
    @Test
    fun recordDetailWithVerification() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dao = com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao()
        val id = com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit<Long> {
            dao.insert(
                com.afterow.sanyaoyi.data.DivinationRecord(
                    createdAt = System.currentTimeMillis(),
                    source = com.afterow.sanyaoyi.data.RecordSource.TIME,
                    dateTime = "2026-12-13T12:27", lines = "[1,0,1]",
                    changingLines = "[1]", chart = "[]",
                    manGua = "兑", bianGua = "巽",
                    question = "下个月的项目能顺利上线吗", judgment = "",
                    feedback = "12月22日收到新公司 offer，薪资涨约 30%，已在年前离职入职。",
                    verification = com.afterow.sanyaoyi.data.Verification.YES,
                    verifyDate = "2026-12-22"
                )
            )
        }.get()
        val intent = RecordDetailActivity.createIntent(context, id)
        val activity = Robolectric.buildActivity(RecordDetailActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals("2026-12-22", activity.findViewById<android.widget.TextView>(R.id.verifyDateText).text.toString())
        org.junit.Assert.assertEquals(
            "✓ 应验", activity.findViewById<android.widget.TextView>(R.id.verifyYes).text.toString()
        )
        shot(activity.window.decorView, "39_record_detail_verification")
    }

    /** 应期日历页：塞入四种状态的卦例并截图，验证统计与详情 */
    @Test
    fun verifyCalendarPage() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dao = com.afterow.sanyaoyi.data.AppDatabase.get(context).recordDao()
        com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit {
            // 清空历史测试数据，保证统计断言独立
            dao.getAll().forEach { dao.deleteById(it.id) }
            // 13 号放三条不同状态（应验/部分/未验），16 号一条待验证：统计仍是 1/1/1/1
            val rows = listOf(
                Triple(com.afterow.sanyaoyi.data.Verification.YES, "2026-12-13", "换工作的时机"),
                Triple(com.afterow.sanyaoyi.data.Verification.PART, "2026-12-13", "投资时机"),
                Triple(com.afterow.sanyaoyi.data.Verification.NO, "2026-12-13", "出行平安"),
                Triple(com.afterow.sanyaoyi.data.Verification.PENDING, "2026-12-16", "感情走向")
            )
            rows.forEachIndexed { i, (state, day, q) ->
                dao.insert(
                    com.afterow.sanyaoyi.data.DivinationRecord(
                        createdAt = 1765500000000L + i,
                        source = com.afterow.sanyaoyi.data.RecordSource.TIME,
                        dateTime = "${day}T12:27", lines = "[1,0,1]",
                        changingLines = "[1]", chart = "[]",
                        manGua = "水雷屯", bianGua = "水泽节",
                        question = q, judgment = "",
                        feedback = if (state == com.afterow.sanyaoyi.data.Verification.YES)
                            "收到新公司 offer，薪资涨约 30%，年前入职。" else "",
                        verification = state,
                        verifyDate = if (state == com.afterow.sanyaoyi.data.Verification.YES) "2026-12-22" else ""
                    )
                )
            }
        }.get()
        val intent = VerifyCalendarActivity.createIntent(context)
        val activity = Robolectric.buildActivity(VerifyCalendarActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals("1", activity.findViewById<android.widget.TextView>(R.id.statYes).text.toString())
        org.junit.Assert.assertEquals("1", activity.findViewById<android.widget.TextView>(R.id.statPart).text.toString())
        // 选中 13 日应验卦例，展示详情卡片
        val grid = activity.findViewById<android.widget.GridLayout>(R.id.calendarGrid)
        val cell13 = grid.findViewWithTag<android.view.View>("cal_2026-12-13")
        org.junit.Assert.assertNotNull("13 日格子应存在", cell13)
        cell13.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(
            android.view.View.VISIBLE,
            activity.findViewById<android.view.View>(R.id.detailCard).visibility
        )
        // 13 号当天三条不同状态：详情列出全部 3 条，数量文本与圆点角标正确
        val detailList = activity.findViewById<android.widget.LinearLayout>(R.id.detailList)
        org.junit.Assert.assertEquals("详情应列出当天全部 3 条", 3, detailList.childCount)
        org.junit.Assert.assertEquals("共 3 条",
            activity.findViewById<android.widget.TextView>(R.id.detailCount).text.toString())
        val badgeCount = cell13.findViewWithTag<android.view.View>("count_3")
        org.junit.Assert.assertNotNull("13 号应显示数量角标 3", badgeCount)
        val dots = cell13.findViewWithTag<android.view.View>("dots_3") as android.view.ViewGroup
        org.junit.Assert.assertNotNull("13 号应显示多色圆点容器", dots)
        val dotRow = dots.findViewWithTag<android.view.View>("dotRow") as android.view.ViewGroup
        org.junit.Assert.assertEquals("三种状态应画三个色点", 3, dotRow.childCount)
        // 验证圆点行严格居中：圆点行中心与格子中心偏差 <= 2px
        val cellVg = cell13 as android.view.ViewGroup
        val cellCenter = cellVg.width / 2f
        val dotRowCenter = dotRow.left + dotRow.width / 2f
        org.junit.Assert.assertTrue(
            "圆点行应居中：cellCenter=$cellCenter dotRowCenter=$dotRowCenter",
            kotlin.math.abs(cellCenter - dotRowCenter) <= 2f
        )
        // 点详情里的卦例应弹出编辑浮窗，且浮窗含应验结果/时间、所问、断语
        detailList.getChildAt(0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val editDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("点卦例应弹出编辑浮窗", editDialog)
        val sheetView = editDialog!!.window!!.decorView
        org.junit.Assert.assertNotNull("浮窗应含应验结果选项", findText(sheetView, "应验结果"))
        org.junit.Assert.assertNotNull("浮窗应含应验时间", findText(sheetView, "应验时间"))
        org.junit.Assert.assertNotNull("浮窗应含所问输入框", sheetView.findViewById<android.view.View>(R.id.questionInput))
        org.junit.Assert.assertNotNull("浮窗应含断语输入框", sheetView.findViewById<android.view.View>(R.id.judgmentInput))
        org.junit.Assert.assertNotNull("浮窗应含后续发展输入框", sheetView.findViewById<android.view.View>(R.id.feedbackInput))
        editDialog.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "40_verify_calendar")
    }

    /** 编辑出生时间弹窗：夜间全深色 + 滚轮反色 */
    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun dateTimePickerNight() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dialog = com.afterow.sanyaoyi.widgets.DateTimePickerDialog(
            ctx, LocalDateTime.of(2026, 12, 12, 12, 27)
        ) { }
        dialog.show()
        shadowOf(Looper.getMainLooper()).idle()
        shot(dialog.window!!.decorView, "41_datetime_picker_night")
        dialog.dismiss()
    }

    /** 专业细盘完整功能预览：胎命身 + 流时 + 干支关系连线（所有两两） */
    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun baziDetailFullFeatures() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.afterow.sanyaoyi.paipan.PaipanPrefs.reset(ctx)
        // 开启流时开关
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setMajor(ctx, "scroll_time", true)
        // 开启所有细盘字段，便于观察
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setMajor(ctx, "scroll_day", true)
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setMajor(ctx, "scroll_month", true)
        val intent = BaziActivity.createIntent(ctx, LocalDateTime.of(2026, 12, 12, 12, 27, 36))
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        // 开胎命身
        activity.fetalBodyMode = true
        // 选中流月/流日/流时，使细盘出现流运列
        activity.vm.monthIndex = 0
        activity.vm.dayIndex = 0
        val yr = activity.years.getOrNull(activity.vm.yearIndex)
        val mo = yr?.months?.getOrNull(0)
        if (mo != null && mo.days.isNotEmpty()) {
            activity.days = mo.days
            activity.vm.dayIndex = 0
            activity.hours = activity.days[0].getHours()
            activity.hourIndex = 0
        }
        val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
        tabs.getTabAt(2)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(activity)
        shot(activity.window.decorView, "50_bazi_detail_full_features_night")
        com.afterow.sanyaoyi.paipan.PaipanPrefs.reset(ctx)
    }

    /** 干支关系图：细盘神煞下方入口按钮 → 点击进入独立页 → 独立页类型按钮显隐 */
    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun relationGraphInteractions() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.afterow.sanyaoyi.paipan.PaipanPrefs.reset(ctx)
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setMajor(ctx, "scroll_time", true)
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setMajor(ctx, "scroll_day", true)
        com.afterow.sanyaoyi.paipan.PaipanPrefs.setMajor(ctx, "scroll_month", true)
        val intent = BaziActivity.createIntent(ctx, LocalDateTime.of(2026, 12, 12, 12, 27, 36))
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        activity.fetalBodyMode = true
        activity.vm.monthIndex = 0
        activity.vm.dayIndex = 0
        val yr = activity.years.getOrNull(activity.vm.yearIndex)
        val mo = yr?.months?.getOrNull(0)
        if (mo != null && mo.days.isNotEmpty()) {
            activity.days = mo.days
            activity.vm.dayIndex = 0
            activity.hours = activity.days[0].getHours()
            activity.hourIndex = 0
        }
        val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
        tabs.getTabAt(2)?.select()
        shadowOf(Looper.getMainLooper()).idle()

        fun findView(v: View, predicate: (View) -> Boolean): View? {
            if (predicate(v)) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findView(v.getChildAt(i), predicate)?.let { return it }
            return null
        }

        // 1) 细盘里应有入口按钮，且不再是常驻的关系图画布
        val entry = findView(activity.window.decorView) { v ->
            v is android.widget.TextView && v.text?.toString()?.contains("干支关系图") == true && v.isClickable
        }
        org.junit.Assert.assertNotNull("细盘应有干支关系图入口按钮", entry)
        // 细盘不再内嵌类型筛选按钮（合冲刑害克生那排已迁到独立页）
        val inlineKindBtn = findView(activity.window.decorView) { v ->
            v is android.widget.TextView && v.isClickable &&
                v.text?.toString() in setOf("合", "冲", "刑", "害", "克", "生")
        }
        org.junit.Assert.assertNull("细盘不应再内嵌关系类型按钮", inlineKindBtn)
        scrollBottom(activity)
        shot(activity.window.decorView, "53_detail_graph_entry")

        // 2) 点击入口 → 启动独立页
        entry!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val started = shadowOf(activity).nextStartedActivity
        org.junit.Assert.assertEquals(
            RelationGraphActivity::class.java.name,
            started?.component?.className
        )
        val graphActivity = Robolectric.buildActivity(
            RelationGraphActivity::class.java, started
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        // 3) 独立页默认全类型，连线用主表的 RelationDrawable
        var drawableCount = 0
        fun countDrawables(v: View) {
            if (v.background is RelationDrawable) drawableCount++
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) countDrawables(v.getChildAt(i))
        }
        countDrawables(graphActivity.window.decorView)
        org.junit.Assert.assertTrue("独立页应含 RelationDrawable 连线", drawableCount >= 2)
        shot(graphActivity.window.decorView, "54_graph_page_all")

        // 4) 点击「生」按钮关掉生链，连线重绘但不减少画布
        val shengBtn = findView(graphActivity.window.decorView) { v ->
            v is android.widget.TextView && v.text?.toString() == "生" && v.isClickable
        }
        org.junit.Assert.assertNotNull("独立页应有生类型按钮", shengBtn)
        shengBtn!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        shot(graphActivity.window.decorView, "55_graph_page_no_sheng")

        com.afterow.sanyaoyi.paipan.PaipanPrefs.reset(ctx)
    }

    /** 反射读取预览页当前水墨 bitmap，验证切换确实生成了图 */
    private fun inkField(activity: BaziSharePreviewActivity): android.graphics.Bitmap? = runCatching {
        val f = BaziSharePreviewActivity::class.java.getDeclaredField("inkBitmap")
        f.isAccessible = true
        f.get(activity) as? android.graphics.Bitmap
    }.getOrNull()
}
