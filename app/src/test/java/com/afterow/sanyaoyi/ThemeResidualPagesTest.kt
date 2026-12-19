package com.afterow.sanyaoyi

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 残余页面换肤回归：此前时间选择器、记录编辑弹窗、八字聚焦色等以代码写死颜色，
 * 绕过主题系统。此处验证这些语义色已纳入主题映射，随六套主题变化。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class ThemeResidualPagesTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        ThemeManager.set(context, AppTheme.CLASSIC)
    }

    @Test
    fun `新纳入的语义色均已映射到主题属性`() {
        listOf(
            R.color.on_accent,
            R.color.bazi_focus_bg,
            R.color.bazi_focus_stroke,
        ).forEach { colorRes ->
            assertTrue(
                "颜色 ${context.resources.getResourceName(colorRes)} 应映射到主题属性",
                ThemeColorMap.ATTRS.containsKey(colorRes)
            )
        }
    }

    @Test
    fun `六套主题均定义 onAccent 与八字聚焦色属性`() {
        val themes = listOf(
            R.style.Theme_Sanyaoyi, R.style.Theme_Sanyaoyi_Warm,
            R.style.Theme_Sanyaoyi_Celadon, R.style.Theme_Sanyaoyi_Vermilion,
            R.style.Theme_Sanyaoyi_Cosmos, R.style.Theme_Sanyaoyi_Mono
        )
        val attrs = intArrayOf(R.attr.onAccent, R.attr.baziFocusBg, R.attr.baziFocusStroke)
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
    fun `AppColors取强调前景色随主题变化`() {
        AppColors.init(context)
        ThemeManager.set(context, AppTheme.MONO)
        val monoOnAccent = AppColors.c(R.color.on_accent)
        assertEquals(
            ThemeManager.colorOf(context, AppTheme.MONO, R.attr.onAccent),
            monoOnAccent
        )
        ThemeManager.set(context, AppTheme.CLASSIC)
        assertNotEquals("墨白与原版的强调前景色应不同", monoOnAccent, AppColors.c(R.color.on_accent))
    }

    @Test
    fun `八字聚焦底色随主题变化`() {
        AppColors.init(context)
        ThemeManager.set(context, AppTheme.MONO)
        val mono = AppColors.c(R.color.bazi_focus_bg)
        assertEquals(
            ThemeManager.colorOf(context, AppTheme.MONO, R.attr.baziFocusBg),
            mono
        )
        ThemeManager.set(context, AppTheme.CELADON)
        assertNotEquals("墨白与青瓷的聚焦底色应不同", mono, AppColors.c(R.color.bazi_focus_bg))
    }
}
