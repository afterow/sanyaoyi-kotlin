package com.afterow.sanyaoyi.paipan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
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
}
