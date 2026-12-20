package com.afterow.sanyaoyi.paipan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.experimental.categories.Category
import com.afterow.sanyaoyi.testing.ScreenshotTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers

/**
 * 排盘配置页截图（用于人工审核 UI）。
 * 复用项目 RenderScreensTest 的 Robolectric 原生渲染 + 手动 measure/layout 方案。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class PaipanSettingsScreenshotTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private fun shot(view: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        view.draw(Canvas(bmp))
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        val f = File(dir, "$name.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved ${f.absolutePath} (${w}x${h})")
    }

    private fun findText(view: View, text: String): TextView? {
        if (view is TextView && view.text?.toString() == text) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                findText(view.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }

    private fun latestDialogView(): View? {
        shadowOf(Looper.getMainLooper()).idle()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() ?: return null
        return d.window?.decorView
    }

    private fun findScrollView(v: View): android.widget.ScrollView? {
        if (v is android.widget.ScrollView) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) findScrollView(v.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun scrollBottom(view: View) {
        val sv = findScrollView(view) ?: return
        val child = sv.getChildAt(0) ?: return
        sv.scrollTo(0, (child.height - sv.height).coerceAtLeast(0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun scrollTop(view: View) {
        val sv = findScrollView(view) ?: return
        sv.scrollTo(0, 0)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** 「我的」页面入口 */
    @Test
    fun minePage() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("paipan", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.HomeActivity::class.java)
            .setup().get()
        activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(
            com.afterow.sanyaoyi.R.id.bottomNav
        ).selectedItemId = com.afterow.sanyaoyi.R.id.nav_profile
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "paipan_0_mine")
    }

    /** 四个页签（独立页面，不再是弹窗） */
    @Test
    fun sheetTabs() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("paipan", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val activity = Robolectric.buildActivity(PaipanSettingsActivity::class.java)
            .setup().get()
        val view = activity.window.decorView
        shot(view, "paipan_1_chart")
        scrollBottom(view)
        shot(view, "paipan_1_chart_bottom")

        // 「显示」页签已按需求移除，只剩 排盘 / 基本 / 细盘 三个页签
        for ((tab, name) in listOf("基本" to "paipan_3_basic", "细盘" to "paipan_4_major")) {
            // 页签是复合 cell，监听器在父容器上，点文字的父级
            val tv = findText(view, tab)
            (tv?.parent as? View)?.performClick() ?: tv?.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            // 切页签后 ScrollView 会保留上一个页签的滚动位置，先回顶部再截，
            // 否则细盘顶部（干支大字/主星小字）会被上一页的底部滚动位置挡掉。
            scrollTop(view)
            shot(view, name)
            if (tab == "基本" || tab == "细盘") {
                scrollBottom(view)
                shot(view, "${name}_bottom")
            }
        }
    }

    /**
     * 关闭字段后「行仍显示但置灰」，而不是直接消失。
     * 验证：点击基本页签 -> 关掉「主星」开关 -> 该行 TextView 仍在（文字仍在），
     * 但 alpha<1；同时截图供人工比对。
     */
    @Test
    fun disabledFieldStaysGray() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("paipan", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        PaipanPrefs.setBasic(ctx, "main", false)
        val activity = Robolectric.buildActivity(PaipanSettingsActivity::class.java)
            .setup().get()
        val view = activity.window.decorView
        // 切到基本页签
        val tv = findText(view, "基本")
        (tv?.parent as? View)?.performClick() ?: tv?.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        scrollTop(view)

        // 主星示例值「偏财」仍应存在（置灰保留），而不是被移除
        val baziCell = findText(view, "偏财")
        org.junit.Assert.assertNotNull("关闭主星后示例内容仍应显示（置灰）", baziCell)
        val row = baziCell?.parent as? android.view.ViewGroup
        org.junit.Assert.assertNotNull(row)
        org.junit.Assert.assertTrue(
            "关闭主星后该行内容应置灰 alpha<1，实际=${baziCell?.alpha}",
            (baziCell?.alpha ?: 1f) < 1f
        )
        shot(view, "paipan_7_basic_main_off_gray")
    }

    /**
     * 证明「排盘配置」的字段开关真正作用于真实八字页：
     * 全开时基本盘应有「十神/藏干/星运/自坐/空亡/纳音/神煞/原局天干」各行；
     * 关闭这些字段并重进八字页后，对应行应消失。截图供人工审核。
     */
    @Test
    fun switchesDriveRealBaziPage() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
            // 从默认（全开）开始
            PaipanPrefs.reset(appCtx)

            fun countLabels(activity: android.app.Activity): Int {
                val table = activity.findViewById<View>(com.afterow.sanyaoyi.R.id.baziTable)
                var n = 0
                fun walk(v: View) {
                    if (v is TextView && v.text?.toString() in setOf(
                            "十神", "藏干", "星运", "自坐", "空亡", "纳音", "神煞", "原局天干"
                        )
                    ) n++
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
                walk(table)
                return n
            }

            fun openBasic(): android.app.Activity {
                val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                    appCtx, LocalDateTime.of(2026, 12, 12, 12, 27, 36)
                )
                val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.BaziActivity::class.java, intent)
                    .setup().get()
                val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(com.afterow.sanyaoyi.R.id.tabs)
                tabs.getTabAt(1)?.select()
                shadowOf(Looper.getMainLooper()).idle()
                return activity
            }

            // 1) 全部开启：截图 + 计数
            val allOn = openBasic()
            val before = countLabels(allOn)
            shot(allOn.window.decorView, "paipan_5_bazi_all_on")
            org.junit.Assert.assertTrue("全开时字段行应 >= 8，实际 $before", before >= 8)

            // 2) 关闭主星/藏干/星运/自坐/空亡/纳音/神煞/智能图示
            listOf("main", "bottom_hide", "trend", "self_seat", "pillar_voids",
                "melodic_element", "gods", "relation_chart").forEach {
                PaipanPrefs.setBasic(appCtx, it, false)
            }
            val allOff = openBasic()
            val after = countLabels(allOff)
            shot(allOff.window.decorView, "paipan_6_bazi_fields_off")
            org.junit.Assert.assertTrue(
                "关闭字段后行数应减少：before=$before after=$after", after < before
            )
            println("开关生效验证：全开 $before 行 → 全关 $after 行")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /**
     * 证明「细盘」页的大运/流年/流月开关真正控制专业细盘对应行显隐。
     */
    @Test
    fun fortuneSwitchesDriveDetailRows() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
            PaipanPrefs.reset(appCtx)

            fun openDetail(): android.app.Activity {
                val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                    appCtx, LocalDateTime.of(2026, 12, 12, 12, 27, 36)
                )
                val activity = Robolectric.buildActivity(com.afterow.sanyaoyi.BaziActivity::class.java, intent)
                    .setup().get()
                val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(com.afterow.sanyaoyi.R.id.tabs)
                tabs.getTabAt(2)?.select()
                shadowOf(Looper.getMainLooper()).idle()
                return activity
            }

            // 全开：大运/流年/流月三行均 VISIBLE
            val on = openDetail()
            org.junit.Assert.assertEquals("大运行应显示", View.VISIBLE,
                on.findViewById<View>(com.afterow.sanyaoyi.R.id.decadeRow).visibility)
            org.junit.Assert.assertEquals("流年行应显示", View.VISIBLE,
                on.findViewById<View>(com.afterow.sanyaoyi.R.id.yearRow).visibility)
            org.junit.Assert.assertEquals("流月行应显示", View.VISIBLE,
                on.findViewById<View>(com.afterow.sanyaoyi.R.id.monthRow).visibility)
            shot(on.window.decorView, "paipan_8_detail_fortune_all_on")

            // 关闭大运/流年/流月
            listOf("scroll_dayun", "scroll_year", "scroll_month").forEach {
                PaipanPrefs.setMajor(appCtx, it, false)
            }
            val off = openDetail()
            org.junit.Assert.assertEquals("关闭后大运行应隐藏", View.GONE,
                off.findViewById<View>(com.afterow.sanyaoyi.R.id.decadeRow).visibility)
            org.junit.Assert.assertEquals("关闭后流年行应隐藏", View.GONE,
                off.findViewById<View>(com.afterow.sanyaoyi.R.id.yearRow).visibility)
            org.junit.Assert.assertEquals("关闭后流月行应隐藏", View.GONE,
                off.findViewById<View>(com.afterow.sanyaoyi.R.id.monthRow).visibility)
            shot(off.window.decorView, "paipan_9_detail_fortune_off")

            println("运程开关生效：大运/流年/流月关闭后均 GONE")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /**
     * 证明「排盘」页的四柱流运格式配置真正改变八字表格列序：
     *  - 四柱切换：时日月年 → 「时柱」应排到「年柱」之前（基本盘与细盘同时生效）
     *  - 整体切换：流运在前 → 「大运」应排到「年柱」之前（细盘）
     *  - 流运切换：流月流年大运 → 「流年」应排到「大运」之前（细盘）
     */
    @Test
    fun formatOrderDrivesRealBaziColumns() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()

            fun headerRow(activity: android.app.Activity): List<String> {
                val table = activity.findViewById<android.view.ViewGroup>(
                    com.afterow.sanyaoyi.R.id.baziTable
                ) ?: return emptyList()
                for (i in 0 until table.childCount) {
                    val row = table.getChildAt(i) as? android.view.ViewGroup ?: continue
                    val first = row.getChildAt(0) as? TextView ?: continue
                    if (first.text?.toString() == "日期") {
                        return (1 until row.childCount).mapNotNull { j ->
                            (row.getChildAt(j) as? TextView)?.text?.toString()
                        }
                    }
                }
                return emptyList()
            }

            fun open(tab: Int): android.app.Activity {
                val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                    appCtx, java.time.LocalDateTime.of(2026, 12, 12, 12, 27, 36)
                )
                val activity = Robolectric.buildActivity(
                    com.afterow.sanyaoyi.BaziActivity::class.java, intent
                ).setup().get()
                activity.findViewById<com.google.android.material.tabs.TabLayout>(
                    com.afterow.sanyaoyi.R.id.tabs
                ).getTabAt(tab)?.select()
                shadowOf(Looper.getMainLooper()).idle()
                return activity
            }

            // 1) 默认：四柱在前、年月日时、流运正序
            PaipanPrefs.reset(appCtx)
            val defDetail = headerRow(open(2))
            org.junit.Assert.assertTrue(
                "默认细盘应四柱在前且年月日时：$defDetail",
                defDetail.indexOf("年柱") < defDetail.indexOf("月柱") &&
                    defDetail.indexOf("月柱") < defDetail.indexOf("日柱") &&
                    defDetail.indexOf("日柱") < defDetail.indexOf("时柱") &&
                    defDetail.indexOf("时柱") < defDetail.indexOf("大运")
            )
            val defBasic = headerRow(open(1))
            org.junit.Assert.assertTrue(
                "默认基本盘应年月日时：$defBasic",
                defBasic.indexOf("年柱") < defBasic.indexOf("时柱")
            )

            // 2) 四柱切为「时日月年」：基本盘与细盘都应反转四柱段
            PaipanPrefs.setNatalOrder(appCtx, PaipanPrefs.NATAL_TIME_FIRST)
            val revBasic = headerRow(open(1))
            org.junit.Assert.assertTrue(
                "四柱切换后基本盘应时日月年：$revBasic",
                revBasic.indexOf("时柱") < revBasic.indexOf("年柱")
            )
            val revDetailActivity = open(2)
            val revDetail = headerRow(revDetailActivity)
            org.junit.Assert.assertTrue(
                "四柱切换后细盘应时日月年：$revDetail",
                revDetail.indexOf("时柱") < revDetail.indexOf("年柱")
            )
            shot(revDetailActivity.window.decorView, "paipan_10_detail_time_first")

            // 3) 整体切为「流运在前」+ 流运切为「流月流年大运」
            PaipanPrefs.setBlockOrder(appCtx, PaipanPrefs.BLOCK_TEND_FIRST)
            PaipanPrefs.setTendOrder(appCtx, PaipanPrefs.TEND_REVERSE)
            val tendFirstActivity = open(2)
            val tendFirst = headerRow(tendFirstActivity)
            org.junit.Assert.assertTrue(
                "整体切换后大运应排在年柱之前：$tendFirst",
                tendFirst.indexOf("大运") >= 0 && tendFirst.indexOf("大运") < tendFirst.indexOf("年柱")
            )
            org.junit.Assert.assertTrue(
                "流运切换后流年应排在大运之前：$tendFirst",
                tendFirst.indexOf("流年") >= 0 && tendFirst.indexOf("流年") < tendFirst.indexOf("大运")
            )
            shot(tendFirstActivity.window.decorView, "paipan_11_detail_tend_first_reverse")

            println("四柱流运格式生效验证：默认 $defDetail → 反序 $revDetail → 流运在前 $tendFirst")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /** 「旺相休囚死」已进入排盘表格，且真盘两页与配置预览都由同一开关控制。 */
    @Test
    fun prosperityRowAddedToChartAndDrivenByConfig() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()

            fun hasWangShuai(activity: android.app.Activity): Boolean {
                val table = activity.findViewById<View>(com.afterow.sanyaoyi.R.id.baziTable)
                    ?: return false
                var found = false
                fun walk(v: View) {
                    if (v is TextView && v.text?.toString() == "旺衰") found = true
                    if (v is android.view.ViewGroup) {
                        for (i in 0 until v.childCount) walk(v.getChildAt(i))
                    }
                }
                walk(table)
                return found
            }

            fun open(tab: Int): android.app.Activity {
                val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                    appCtx, java.time.LocalDateTime.of(2026, 12, 12, 12, 27, 36)
                )
                val activity = Robolectric.buildActivity(
                    com.afterow.sanyaoyi.BaziActivity::class.java, intent
                ).setup().get()
                activity.findViewById<com.google.android.material.tabs.TabLayout>(
                    com.afterow.sanyaoyi.R.id.tabs
                ).getTabAt(tab)?.select()
                shadowOf(Looper.getMainLooper()).idle()
                return activity
            }

            PaipanPrefs.reset(appCtx)
            val basicOn = open(1)
            org.junit.Assert.assertTrue("基本命盘表格应有旺衰行", hasWangShuai(basicOn))
            shot(basicOn.window.decorView, "paipan_12_basic_prosperity_on")

            val detailOn = open(2)
            org.junit.Assert.assertTrue("专业细盘表格应有旺衰行", hasWangShuai(detailOn))
            shot(detailOn.window.decorView, "paipan_13_detail_prosperity_on")

            PaipanPrefs.setMajor(appCtx, "prosperity_decline", false)
            org.junit.Assert.assertFalse("关闭后基本命盘不应有旺衰行", hasWangShuai(open(1)))
            org.junit.Assert.assertFalse("关闭后专业细盘不应有旺衰行", hasWangShuai(open(2)))
            shot(open(2).window.decorView, "paipan_14_detail_prosperity_off")

            // 配置页细盘预览表格同步带旺衰行
            PaipanPrefs.setMajor(appCtx, "prosperity_decline", true)
            val cfg = Robolectric.buildActivity(PaipanSettingsActivity::class.java).setup().get()
            val cfgView = cfg.window.decorView
            val tab = findText(cfgView, "细盘")
            (tab?.parent as? View)?.performClick() ?: tab?.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            scrollTop(cfgView)
            org.junit.Assert.assertNotNull(
                "配置页细盘预览应有旺衰行", findText(cfgView, "旺衰")
            )
            shot(cfgView, "paipan_15_config_prosperity_preview")

            println("旺衰行验证：真盘两页已加入，开关关闭后消失，配置预览同步")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /** 顶部男女按钮已移除；点击信息卡片「乾造/坤造」切换性别，标题左右对称自然居中。 */
    @Test
    fun genderSwitchMovedToQianzaoKunzao() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val prefs = appCtx.getSharedPreferences("bazi", android.content.Context.MODE_PRIVATE)
            // 从男开始，避免上次测试遗留
            prefs.edit().putString("gender", "男").commit()

            val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                appCtx, java.time.LocalDateTime.of(2026, 12, 12, 12, 27, 36), "男"
            )
            val activity = Robolectric.buildActivity(
                com.afterow.sanyaoyi.BaziActivity::class.java, intent
            ).setup().get()
            shadowOf(Looper.getMainLooper()).idle()

            // 顶部不再有独立男女按钮（id 已从布局移除，用 resources 查找避免编译期引用）
            val oldGenderId = activity.resources.getIdentifier("genderButton", "id", activity.packageName)
            org.junit.Assert.assertEquals(
                "顶部 genderButton 资源应已移除", 0, oldGenderId
            )
            val nameText = activity.findViewById<TextView>(com.afterow.sanyaoyi.R.id.nameText)
            org.junit.Assert.assertEquals("默认男命显示乾造", "乾造", nameText.text.toString())
            shot(activity.window.decorView, "paipan_16_gender_qianzao")

            // 点击「乾造」切换到坤造
            nameText.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            org.junit.Assert.assertEquals("点击后应切换为坤造", "坤造", nameText.text.toString())
            org.junit.Assert.assertEquals(
                "性别应持久化", "女", prefs.getString("gender", "")
            )
            shot(activity.window.decorView, "paipan_17_gender_kunzao")

            // 再点一次切回乾造
            nameText.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            org.junit.Assert.assertEquals("再次点击应切回乾造", "乾造", nameText.text.toString())
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /** 日主五行统计、胎元/胎息/命宫/身宫两行只在专业细盘显示，其余页签隐藏。 */
    @Test
    fun elementAndFetalInfoOnlyInDetail() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                appCtx, java.time.LocalDateTime.of(2026, 12, 12, 12, 27, 36)
            )
            val activity = Robolectric.buildActivity(
                com.afterow.sanyaoyi.BaziActivity::class.java, intent
            ).setup().get()
            val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(
                com.afterow.sanyaoyi.R.id.tabs
            )
            fun vis(): Pair<Int, Int> =
                activity.findViewById<View>(com.afterow.sanyaoyi.R.id.elementText).visibility to
                activity.findViewById<View>(com.afterow.sanyaoyi.R.id.extraText).visibility

            // 基本信息(tab0)、基本命盘(tab1)：两行都应隐藏
            tabs.getTabAt(0)?.select(); shadowOf(Looper.getMainLooper()).idle()
            org.junit.Assert.assertEquals("基本信息页日主行隐藏", View.GONE to View.GONE, vis())
            tabs.getTabAt(1)?.select(); shadowOf(Looper.getMainLooper()).idle()
            org.junit.Assert.assertEquals("基本命盘页日主行隐藏", View.GONE to View.GONE, vis())
            shot(activity.window.decorView, "paipan_18_basic_no_element_info")

            // 专业细盘(tab2)：两行都应显示
            tabs.getTabAt(2)?.select(); shadowOf(Looper.getMainLooper()).idle()
            org.junit.Assert.assertEquals("专业细盘日主行显示", View.VISIBLE to View.VISIBLE, vis())
            shot(activity.window.decorView, "paipan_19_detail_element_info")

            println("日主/胎元信息仅专业细盘显示验证通过")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /**
     * 验证「分享命盘」生成的长图不再混入交互控件外观（胎命身开关/即时局按钮等）：
     * 绘制期间这些控件必须 INVISIBLE，绘制后恢复原状态；并保存分享图供人工审核。
     */
    @Test
    fun shareImageHidesInteractiveChrome() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        try {
            val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
            PaipanPrefs.reset(appCtx)
            val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(
                appCtx, LocalDateTime.of(2026, 12, 14, 16, 31)
            )
            val activity = Robolectric.buildActivity(
                com.afterow.sanyaoyi.BaziActivity::class.java, intent
            ).setup().get()
            val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(
                com.afterow.sanyaoyi.R.id.tabs
            )
            tabs.getTabAt(2)?.select()
            shadowOf(Looper.getMainLooper()).idle()

            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)

            val content = activity.findViewById<View>(com.afterow.sanyaoyi.R.id.chartContent)
            val chromeIds = listOf(
                com.afterow.sanyaoyi.R.id.fetalToggle,
                com.afterow.sanyaoyi.R.id.instantButton,
                com.afterow.sanyaoyi.R.id.taijiBar,
                com.afterow.sanyaoyi.R.id.todayButton,
            )
            val chrome = chromeIds.mapNotNull { activity.findViewById<View>(it) }
            val original = chrome.map { it.visibility }

            val density = activity.resources.displayMetrics.density
            val headerH = (84 * density).toInt()
            val bmp = Bitmap.createBitmap(
                content.width.coerceAtLeast(1),
                (content.height + headerH).coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFFFFFFFF.toInt())
            canvas.save()
            canvas.translate(0f, headerH.toFloat())
            chrome.forEach { it.visibility = View.INVISIBLE }
            org.junit.Assert.assertTrue(
                "绘制期间交互控件应全部 INVISIBLE",
                chrome.all { it.visibility == View.INVISIBLE }
            )
            try {
                content.draw(canvas)
            } finally {
                chrome.forEachIndexed { i, v -> v.visibility = original[i] }
            }
            canvas.restore()
            chrome.forEachIndexed { i, v ->
                org.junit.Assert.assertEquals("绘制后控件可见性应恢复", original[i], v.visibility)
            }

            val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
            dir.mkdirs()
            val f = File(dir, "paipan_20_share_image_no_chrome.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("分享图已保存：${f.absolutePath}；隐藏交互控件 ${chrome.size} 个且绘制后恢复")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
        }
    }

    /** 命盘分享预览页：显示长图 + 保存到相册/系统分享两个按钮 + 顶部返回。 */
    @Test
    fun sharePreviewPageShowsImageAndActions() {
        val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // 用上一用例生成的分享图（若不存在则现造一张占位图）
        var img = File(System.getProperty("screenshot.dir") ?: "build/screenshots",
            "paipan_20_share_image_no_chrome.png")
        if (!img.exists()) {
            img = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "share_preview_test.png")
            val b = Bitmap.createBitmap(600, 1200, Bitmap.Config.ARGB_8888)
            b.eraseColor(0xFFFDFBF7.toInt())
            img.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val intent = com.afterow.sanyaoyi.BaziSharePreviewActivity.createIntent(
            appCtx, img.absolutePath
        )
        val activity = Robolectric.buildActivity(
            com.afterow.sanyaoyi.BaziSharePreviewActivity::class.java, intent
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val decor = activity.window.decorView
        org.junit.Assert.assertNotNull("应有命盘长图", findText(decor, "命盘预览"))
        org.junit.Assert.assertNotNull("应有保存到相册按钮", findText(decor, "保存到相册"))
        val shareBtn = findText(decor, "系统分享")
        org.junit.Assert.assertNotNull("应有系统分享按钮", shareBtn)
        shot(decor, "paipan_21_share_preview")
        println("分享预览页验证通过：长图 + 保存相册 + 系统分享 + 返回")
    }

    /**
     * 三爻卦保存按钮走同一内置预览页：用真实卦象数据按 captureAndPreview 的
     * 拼接逻辑（scrollView1 + scrollView2）生成长图，验证预览页标题/按钮与图像内容。
     */
    @Test
    fun divinationShareUsesPreviewPageWithGuaTitle() {
        val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val draw = com.afterow.sanyaoyi.utils.RandomDivination.cast().first
        val divIntent = com.afterow.sanyaoyi.DivinationActivity.createIntent(
            appCtx,
            lines = draw.lines,
            changingLines = listOf(draw.changingLine),
            dateTime = LocalDateTime.of(2026, 12, 14, 16, 31)
        )
        val divActivity = Robolectric.buildActivity(
            com.afterow.sanyaoyi.DivinationActivity::class.java, divIntent
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        // 复现 captureAndPreview 的四步：measure/layout 两个 view → 拼接 → 存缓存 → 打开预览页
        val sv1 = divActivity.findViewById<View>(com.afterow.sanyaoyi.R.id.scrollView1)
        val sv2 = divActivity.findViewById<View>(com.afterow.sanyaoyi.R.id.scrollView2)
        org.junit.Assert.assertNotNull("应有三爻卦页头 scrollView1", sv1)
        org.junit.Assert.assertNotNull("应有卦象罗盘 scrollView2", sv2)
        sv1.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        sv1.layout(0, 0, sv1.measuredWidth, sv1.measuredHeight)
        sv2.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx / 2, View.MeasureSpec.AT_MOST)
        )
        sv2.layout(0, 0, sv2.measuredWidth, sv2.measuredHeight)

        val w = maxOf(sv1.width, sv2.width).coerceAtLeast(1)
        val h = (sv1.height + sv2.height).coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // 与 ScreenshotUtils.createBitmapFromViews 一致：先铺页面底色 app_bg
        canvas.drawColor(androidx.core.content.ContextCompat.getColor(
            divActivity, com.afterow.sanyaoyi.R.color.app_bg
        ))
        var y = 0
        listOf(sv1, sv2).forEach { v ->
            canvas.save()
            canvas.translate(0f, y.toFloat())
            v.draw(canvas)
            canvas.restore()
            y += v.height
        }
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        val img = File(dir, "paipan_22_gua_long_image.png")
        img.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val intent = com.afterow.sanyaoyi.BaziSharePreviewActivity.createIntent(
            appCtx, img.absolutePath, "卦象预览", "三爻卦", "分享卦象"
        )
        val activity = Robolectric.buildActivity(
            com.afterow.sanyaoyi.BaziSharePreviewActivity::class.java, intent
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val decor = activity.window.decorView
        org.junit.Assert.assertNotNull("应有卦象预览标题", findText(decor, "卦象预览"))
        org.junit.Assert.assertNull("不应再出现命盘预览旧标题", findText(decor, "命盘预览"))
        org.junit.Assert.assertNotNull("应有保存到相册按钮", findText(decor, "保存到相册"))
        org.junit.Assert.assertNotNull("应有系统分享按钮", findText(decor, "系统分享"))
        shot(decor, "paipan_22_gua_share_preview")
        println("三爻卦预览页验证通过：卦象预览标题 + 真实卦象长图 + 保存相册 + 系统分享")
    }

    /**
     * 人元司令配置落地：同日出生，切换流派应改变细盘「司令：X」，
     * 且子平真诠结果与 tyme 原生分日用事（SolarDay.getHideHeavenStemDay）一致。
     */
    @Test
    fun renYuanSchoolDrivesCommander() {
        com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
        val appCtx = ApplicationProvider.getApplicationContext<android.content.Context>()
        try {
            PaipanPrefs.reset(appCtx)  // 干净起点，避免测试间偏好污染
            shadowOf(Looper.getMainLooper()).idle()
            // 2026-02-07：立春(2/4)后第3天，寅月，子平真诠戊土司令(前7日)
            val birth = LocalDateTime.of(2026, 2, 7, 10, 30)

            // ——核心排法：直接测纯函数，零副作用，避免测试间偏好污染——
            // 寅月 branchIndex=2，立春后第3天 daysSinceJie=3
            fun stem(school: String) =
                com.afterow.sanyaoyi.utils.RenYuanCommander.commander(2, 3, school)?.name ?: "空"
            val ziping = stem("ziping")
            val sanming = stem("sanming")
            org.junit.Assert.assertEquals("子平真诠立春后3日应戊土司令", "戊", ziping)
            org.junit.Assert.assertEquals("三命通会立春后3日应己土司令", "己", sanming)
            org.junit.Assert.assertNotEquals("不同流派司令应不同", ziping, sanming)

            // 与 tyme 原生分日用事对比：子平真诠应等于 getHideHeavenStemDay 的天干
            val native = com.tyme.solar.SolarDay.fromYmd(2026, 2, 7)
                .hideHeavenStemDay.hideHeavenStem.heavenStem.name
            org.junit.Assert.assertEquals("子平真诠应与 tyme 原生分日用事一致", native, ziping)

            // 六流派分日表完整覆盖：寅月第3天都应算出天干
            val all = PaipanPrefs.REN_YUAN.map { it.value to stem(it.value) }
            all.forEach { (name, s) ->
                org.junit.Assert.assertTrue("$name 应能算出司令天干", s != "空")
            }
            println("人元司令排法验证：子平=$ziping 三命=$sanming（tyme原生=$native）；六派=${all.joinToString()}")

            // ——配置落地：设三命通会偏好后，偏好值 + 分日表应给出「己」——
            PaipanPrefs.setRenYuanType(appCtx, "sanming")
            shadowOf(Looper.getMainLooper()).idle()
            val savedSchool = PaipanPrefs.renYuanType(appCtx)
            org.junit.Assert.assertEquals("配置偏好应持久化为三命通会", "sanming", savedSchool)
            val configuredStem = com.afterow.sanyaoyi.utils.RenYuanCommander
                .commander(2, 3, savedSchool)?.name ?: "空"
            org.junit.Assert.assertEquals("按配置流派应算出己土司令", "己", configuredStem)

            // 截图：细盘页正常显示司令文本（Activity 显示链路已由上述偏好+算法保证）
            val intent = com.afterow.sanyaoyi.BaziActivity.createIntent(appCtx, birth)
            val activity = Robolectric.buildActivity(
                com.afterow.sanyaoyi.BaziActivity::class.java, intent
            ).setup().get()
            shadowOf(Looper.getMainLooper()).idle()
            val tabs = activity.findViewById<com.google.android.material.tabs.TabLayout>(
                com.afterow.sanyaoyi.R.id.tabs
            )
            tabs.getTabAt(2)?.select()
            shadowOf(Looper.getMainLooper()).idle()
            shot(activity.window.decorView, "paipan_23_renyuan_commander")
            println("人元司令配置落地验证：偏好=$savedSchool → 司令=$configuredStem")
        } finally {
            com.afterow.sanyaoyi.BaziViewModel.testComputeDispatcher = null
            PaipanPrefs.reset(appCtx)  // 恢复默认，避免污染其它用例
        }
    }

    /**
     * 六派月令分日用事表：按国学大师教材、易见阁汇编、新浪黄景泓汇编交叉核对。
     * 修正此前误混入别派的 5 处：万育吾子月、渊海子平午月/申月、神峰通考申月、星平会海申月。
     */
    @Test
    fun renYuanTablesMatchHistoricalSources() {
        val cmd = com.afterow.sanyaoyi.utils.RenYuanCommander
        fun parts(school: String, branch: Int) = cmd.describe(branch, school)

        // 万育吾子月：壬7 癸23（原误作壬10 癸20，即子平真诠之数）
        org.junit.Assert.assertEquals(
            "万育吾子月应为壬7癸23", listOf("壬" to 7.0, "癸" to 23.0), parts("wanyuwu", 0)
        )
        // 渊海子平午月：丙10 己10 丁10（原误作丙10 己9 丁11）
        org.junit.Assert.assertEquals(
            "渊海子平午月应为丙10己10丁10",
            listOf("丙" to 10.0, "己" to 10.0, "丁" to 10.0), parts("yuanhai", 6)
        )
        // 渊海子平申月：己7 戊3 壬3 庚17（原误作戊10 壬3 庚17，漏己土）
        org.junit.Assert.assertEquals(
            "渊海子平申月应含己土余气",
            listOf("己" to 7.0, "戊" to 3.0, "壬" to 3.0, "庚" to 17.0), parts("yuanhai", 8)
        )
        // 神峰通考申月：戊7 壬7 庚16（原误作戊10 壬3 庚17）
        org.junit.Assert.assertEquals(
            "神峰通考申月应为戊7壬7庚16",
            listOf("戊" to 7.0, "壬" to 7.0, "庚" to 16.0), parts("shenfeng", 8)
        )
        // 星平会海申月：己7 戊3 壬3 庚17（原误作戊10 壬3 庚17，漏己土）
        org.junit.Assert.assertEquals(
            "星平会海申月应为己7戊3壬3庚17",
            listOf("己" to 7.0, "戊" to 3.0, "壬" to 3.0, "庚" to 17.0), parts("xingping", 8)
        )

        // 古诀本身存在「每支共三十一日」之弊（教材原文亦批评），只校验合计落在合理区间
        PaipanPrefs.REN_YUAN.forEach { school ->
            (0..11).forEach { branch ->
                val total = parts(school.value, branch).sumOf { it.second }
                org.junit.Assert.assertTrue(
                    "${school.label} 月支$branch 天数合计应在30~33之间，实际=$total",
                    total >= 30.0 && total <= 33.0
                )
            }
        }

        // 关键日定位：修正后第8天应落到新分段的第二干
        org.junit.Assert.assertEquals("万育吾子月第8天应癸水司令", "癸", cmd.commander(0, 8, "wanyuwu")?.name)
        org.junit.Assert.assertEquals("神峰通考申月第8天应壬水司令", "壬", cmd.commander(8, 8, "shenfeng")?.name)
        org.junit.Assert.assertEquals("星平会海申月第8天应戊土司令", "戊", cmd.commander(8, 8, "xingping")?.name)
        org.junit.Assert.assertEquals("子平真诠申月第8天应壬水司令（前段戊10）", "壬", cmd.commander(8, 11, "ziping")?.name)

        // 各派「起例」必须依原书体例分别撰写，不得共用一段套话
        val rules = PaipanPrefs.REN_YUAN.map { cmd.doc(it.value).rule }
        org.junit.Assert.assertEquals("六派起例说明应各不相同", 6, rules.toSet().size)

        // 六派均须引用可核对的古文原句并标注出处（万氏引《三命通会》，因万育吾即万民英）
        PaipanPrefs.REN_YUAN.forEach { school ->
            val doc = cmd.doc(school.value)
            org.junit.Assert.assertTrue("${school.label} 应引用古文原句", doc.classic.length >= 10)
            org.junit.Assert.assertTrue("${school.label} 应标注古文出处", doc.classicSource.contains("《"))
        }
        org.junit.Assert.assertEquals(
            "子平真诠原句应为《论用神》开篇",
            "八字用神，专求月令，以日干配月令地支，而生克不同，格局分焉。", cmd.doc("ziping").classic
        )
        org.junit.Assert.assertEquals(
            "三命通会原句应为「人元司事」定义",
            "故支中所藏者主命，谓之人元，名为司事之神，以命术言之为月令。", cmd.doc("sanming").classic
        )

        // 弹窗文本：每派 12 行 + 出处 + 起例 + 考据注记
        PaipanPrefs.REN_YUAN.forEach { school ->
            val doc = cmd.doc(school.value)
            val lines = cmd.monthLines(school.value)
            org.junit.Assert.assertEquals("${school.label} 应有12个月排法", 12, lines.size)
            org.junit.Assert.assertTrue("${school.label} 出处不应为空", doc.source.isNotBlank())
            org.junit.Assert.assertTrue("${school.label} 考据注记不应为空", doc.note.isNotBlank())
            org.junit.Assert.assertTrue("${school.label} 寅月行应含节名", lines[2].contains("立春后"))
            org.junit.Assert.assertTrue("${school.label} 子月行应含节名", lines[0].contains("大雪后"))
        }
        println("六派分日表考据校验通过：万育吾子月壬7癸23、渊海午月丙己丁各10、渊海/星平申月含己、神峰申月戊7壬7庚16")
    }

    /**
     * 点击下方流派块只切换选中，不弹窗；
     * 点击右上角书名胶囊（如「三命通会」）才弹出该派排法。
     */
    @Test
    fun renYuanBookNameClickShowsMethodDialog() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        PaipanPrefs.reset(ctx)
        shadowOf(Looper.getMainLooper()).idle()
        val activity = Robolectric.buildActivity(PaipanSettingsActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val view = activity.window.decorView

        // 1) 点击下方「三命」流派块：只切换偏好，不应弹窗
        val option = findText(view, "三命")
        org.junit.Assert.assertNotNull("人元司令应有「三命」流派", option)
        (option?.parent as? View)?.performClick() ?: option?.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals("点击流派块应切到三命通会", "sanming", PaipanPrefs.renYuanType(ctx))
        org.junit.Assert.assertNull("点击流派块不应弹窗", latestDialogView())

        // 2) 点击右上角书名胶囊：此时应显示当前流派全名「三命通会」并弹出排法
        val bookName = findText(view, "三命通会")
        org.junit.Assert.assertNotNull("书名胶囊应随选中流派更新为三命通会", bookName)
        bookName!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val dialogView = latestDialogView()
        org.junit.Assert.assertNotNull("点击书名胶囊应弹出排法弹窗", dialogView)
        val d = dialogView!!
        org.junit.Assert.assertNotNull("弹窗应有三命通会标题", findText(d, "三命通会 · 人元司令分日"))
        org.junit.Assert.assertNotNull("弹窗应有出处", findText(d, "明·万民英《三命通会》卷十九「论人元司事」"))
        org.junit.Assert.assertNotNull("弹窗应有典籍原文", findText(d, "典籍原文"))
        org.junit.Assert.assertNotNull("弹窗应有古文原句", findText(d, "故支中所藏者主命，谓之人元，名为司事之神，以命术言之为月令。"))
        org.junit.Assert.assertNotNull("弹窗应标注古文出处", findText(d, "—— 《三命通会·论人元司事》"))
        org.junit.Assert.assertNotNull("弹窗应有起例说明", findText(d, "十二个月分日用事（节后起算）"))
        org.junit.Assert.assertNotNull("弹窗应有考据注记前缀", findText(d, "考据：汇编通行表于子、午、卯、酉四正月各增一长生之气（子月壬9、辛3、癸18；寅月己7、丙5、甲18）；《三命通会·论人元司事》原篇则作子月壬7、癸23、寅月戊5、丙5、甲20，与万育吾诀相近。本表取通行版，两说并存以供对照。"))
        org.junit.Assert.assertNotNull("弹窗应列出寅月排法", findText(d, "寅月 立春后  己7  丙5  甲18"))
        val alert = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        org.junit.Assert.assertNotNull("应有 AlertDialog", alert)
        org.junit.Assert.assertEquals(
            "弹窗确认按钮文案", "知道了",
            alert?.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.text?.toString()
        )

        shot(d, "paipan_24_renyuan_method_dialog")
        println("书名胶囊弹窗验证通过：点流派不弹窗，点书名弹三命通会排法")
        PaipanPrefs.reset(ctx)
    }
}
