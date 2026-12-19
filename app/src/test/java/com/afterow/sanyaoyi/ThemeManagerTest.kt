package com.afterow.sanyaoyi

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeManagerTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        ThemeManager.set(context, AppTheme.CLASSIC)
    }

    @Test
    fun `默认主题为原版清和且六套主题齐全`() {
        ThemeManager.set(context, AppTheme.CLASSIC)
        assertEquals(AppTheme.CLASSIC, ThemeManager.current(context))
        assertEquals(6, AppTheme.entries.size)
        assertEquals(
            setOf("classic", "warm_paper", "celadon", "vermilion", "cosmos", "mono"),
            AppTheme.entries.map { it.id }.toSet()
        )
    }

    @Test
    fun `主题选择写入偏好并可持久化恢复`() {
        ThemeManager.set(context, AppTheme.VERMILION)
        assertEquals(AppTheme.VERMILION, ThemeManager.current(context))
        assertEquals(R.style.Theme_Sanyaoyi_Vermilion, ThemeManager.styleRes(context))
    }

    @Test
    fun `原版主题跟随深浅模式其他主题固定明暗`() {
        ThemeManager.set(context, AppTheme.CLASSIC)
        assertTrue(AppTheme.CLASSIC.followsNightMode)

        ThemeManager.set(context, AppTheme.WARM_PAPER)
        assertFalse(Appearance.isDark(context))
        assertFalse(AppTheme.WARM_PAPER.dark)

        ThemeManager.set(context, AppTheme.COSMOS)
        assertTrue(Appearance.isDark(context))
        assertTrue(AppTheme.COSMOS.dark)
    }

    @Test
    fun `不同主题解析出不同主题色`() {
        val classicBg = ThemeManager.colorOf(context, AppTheme.CLASSIC, R.attr.appBg)
        val cosmosBg = ThemeManager.colorOf(context, AppTheme.COSMOS, R.attr.appBg)
        val monoBg = ThemeManager.colorOf(context, AppTheme.MONO, R.attr.appBg)
        assertNotEquals(classicBg, cosmosBg)
        assertNotEquals(cosmosBg, monoBg)
    }

    @Test
    fun `AppColors按当前主题取色而非固定字面值`() {
        AppColors.init(context)
        ThemeManager.set(context, AppTheme.MONO)
        val expected = ThemeManager.colorOf(context, AppTheme.MONO, R.attr.appBg)
        assertEquals(expected, AppColors.c(R.color.app_bg))
    }
}
