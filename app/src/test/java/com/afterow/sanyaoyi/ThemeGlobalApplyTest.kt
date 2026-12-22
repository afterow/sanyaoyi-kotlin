package com.afterow.sanyaoyi

import android.content.res.ColorStateList
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 主题全局应用回归：确保六套主题覆盖所有页面所需属性，
 * 底部导航颜色随主题变化，主题切换递增版本触发页面重建。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class ThemeGlobalApplyTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        ThemeManager.set(context, AppTheme.CLASSIC)
    }

    @Test
    fun `主题切换递增版本号以触发页面重建`() {
        ThemeManager.set(context, AppTheme.CLASSIC)
        val before = ThemeManager.revision(context)
        ThemeManager.set(context, AppTheme.CELADON)
        assertEquals("切换主题后版本应递增", before + 1, ThemeManager.revision(context))
    }

    @Test
    fun `六套主题均定义全部页面所需属性`() {
        val themes = listOf(
            R.style.Theme_Sanyaoyi, R.style.Theme_Sanyaoyi_Warm,
            R.style.Theme_Sanyaoyi_Celadon, R.style.Theme_Sanyaoyi_Vermilion,
            R.style.Theme_Sanyaoyi_Cosmos, R.style.Theme_Sanyaoyi_Mono
        )
        // 覆盖：通用色 / 八字页 / 学堂 / 配置页 / 卦盘 / 底部导航 / 应期日历
        val attrs = intArrayOf(
            R.attr.appBg, R.attr.appSurface, R.attr.appText, R.attr.appAccent,
            R.attr.baziBg, R.attr.baziInk, R.attr.baziGold, R.attr.baziGreen,
            R.attr.schoolPaper, R.attr.schoolInk, R.attr.schoolAccent,
            R.attr.cfgPaper, R.attr.cfgInk, R.attr.cfgGreen,
            R.attr.guaPaper, R.attr.guaLine,
            R.attr.navChecked, R.attr.navUnchecked,
            R.attr.verifyYesBg, R.attr.verifyYesStroke
        )
        themes.forEach { style ->
            val ta = android.view.ContextThemeWrapper(context, style).theme
                .obtainStyledAttributes(attrs)
            try {
                attrs.forEachIndexed { i, attr ->
                    assertTrue(
                        "主题 ${Integer.toHexString(style)} 缺少属性 ${context.resources.getResourceName(attr)}",
                        ta.hasValue(i)
                    )
                }
            } finally {
                ta.recycle()
            }
        }
    }

    @Test
    fun `底部导航颜色选择器随主题变化`() {
        fun navCheckedColor(style: Int): Int {
            val themed = android.view.ContextThemeWrapper(context, style)
            val csl = androidx.core.content.ContextCompat.getColorStateList(
                themed, R.color.nav_item
            ) ?: error("nav_item 解析失败")
            val checkedState = intArrayOf(android.R.attr.state_checked)
            return csl.getColorForState(checkedState, csl.defaultColor)
        }
        val classic = navCheckedColor(R.style.Theme_Sanyaoyi)
        val celadon = navCheckedColor(R.style.Theme_Sanyaoyi_Celadon)
        val vermilion = navCheckedColor(R.style.Theme_Sanyaoyi_Vermilion)
        // 原版蓝、青瓷绿、朱砂红应彼此不同，且各自等于主题属性色
        assertNotEquals("原版与青瓷导航色应不同", classic, celadon)
        assertNotEquals("青瓷与朱砂导航色应不同", celadon, vermilion)
        assertEquals(
            "青瓷导航色应等于 appAccent",
            ThemeManager.colorOf(context, AppTheme.CELADON, R.attr.appAccent),
            celadon
        )
    }

    @Test
    fun `页面标题引用的文字属性在两个主题下解析出不同颜色`() {
        // PageTitle/PageSubtitle 样式已改为 ?attr/appText / ?attr/appText2，
        // 验证这两个属性在浅色与深色主题下确实解析出不同值
        assertNotEquals(
            "原版与墨白的页面标题文字色(appText)应不同",
            ThemeManager.colorOf(context, AppTheme.CLASSIC, R.attr.appText),
            ThemeManager.colorOf(context, AppTheme.MONO, R.attr.appText)
        )
        assertNotEquals(
            "原版与墨白的页面副标题文字色(appText2)应不同",
            ThemeManager.colorOf(context, AppTheme.CLASSIC, R.attr.appText2),
            ThemeManager.colorOf(context, AppTheme.MONO, R.attr.appText2)
        )
    }

    @Test
    fun `主界面在主题切换后重建应用新主题`() {
        ThemeManager.set(context, AppTheme.CLASSIC)
        // 显式把第一个实例收干净：交给 GC 去拆窗口时，残留的 traversal barrier 会让
        // Robolectric 的 removeViewImmediate 抛 IllegalStateException（全量跑时必现）
        val first = Robolectric.buildActivity(HomeActivity::class.java).setup()
        first.get()
        val revAtCreate = ThemeManager.revision(context)
        // 先把主线程队列跑空，让挂起的 traversal 自己收掉 sync barrier，再显式销毁；
        // 否则它留给 GC 去拆窗口时，removeSyncBarrier 会抛 IllegalStateException
        shadowOf(Looper.getMainLooper()).idle()
        first.pause().stop().destroy()

        // 模拟在主题设置页切换主题（版本递增）
        ThemeManager.set(context, AppTheme.MONO)
        assertEquals(revAtCreate + 1, ThemeManager.revision(context))

        // 重新创建的主界面 theme 应解析出墨白的深色背景属性
        val recreated = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        val expectedBg = ThemeManager.colorOf(context, AppTheme.MONO, R.attr.appBg)
        val ta = recreated.theme.obtainStyledAttributes(intArrayOf(R.attr.appBg))
        try {
            assertEquals(
                "重建后主界面 appBg 属性应为当前主题色",
                expectedBg,
                ta.getColor(0, 0)
            )
        } finally {
            ta.recycle()
        }
    }
}
