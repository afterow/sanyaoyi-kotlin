package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Before
import org.junit.Test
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
        BaziActivity::class.java.getDeclaredMethod("shareChart")
            .apply { isAccessible = true }
            .invoke(activity)
        shadowOf(Looper.getMainLooper()).idle()
        val cache = java.io.File(activity.cacheDir, "bazi_chart.png")
        val outDir = System.getProperty("screenshot.dir")?.let { java.io.File(it) }
        if (cache.exists() && outDir != null) {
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
            .selectedItemId = R.id.nav_hexagram
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "23_discover")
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
                        lines = "1,0,1,1,0,1",
                        changingLines = "2",
                        chart = "",
                        manGua = if (i == 0) "山火贲" else "水雷屯",
                        bianGua = if (i == 0) "风火家人" else "水泽节",
                        question = if (i == 0) "年底这笔款能不能到账" else "换工作的时机"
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
    fun divination_p2() = divinationAt(1, "24_divination_p2")

    @Test
    fun divination_p3() = divinationAt(2, "24_divination_p3")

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
}
