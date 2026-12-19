package com.afterow.sanyaoyi

import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 主题风格与夜间模式对齐回归。
 *
 * 修复前两套深浅来源打架：固定主题（如浅色青瓷）下若全局 night mode 残留为夜间，
 * values-night 资源与直接读 uiMode 的绘制会把页面画成深色，与主题配色混搭。
 * 修复后全局 night mode 只认 [Appearance.effectiveMode]：固定主题按其明暗对齐，
 * 原版主题才走用户深浅偏好；深浅开关在固定主题下切回原版，保证点了就变。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppearanceNightModeTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        context.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
            .edit()
            .putInt("night_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            .apply()
        ThemeManager.set(context, AppTheme.CLASSIC)
    }

    @Test
    fun `固定浅色主题强制对齐日间全局模式`() {
        ThemeManager.set(context, AppTheme.CELADON)
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, Appearance.effectiveMode(context))
        assertFalse(Appearance.isDark(context))
    }

    @Test
    fun `固定深色主题强制对齐夜间全局模式`() {
        ThemeManager.set(context, AppTheme.COSMOS)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, Appearance.effectiveMode(context))
        assertTrue(Appearance.isDark(context))
    }

    @Test
    fun `固定主题不受保存的夜间偏好影响`() {
        // 用户此前在原版主题下选了夜间；切到浅色固定主题后不应被夜间偏好污染
        Appearance.setMode(context, AppCompatDelegate.MODE_NIGHT_YES)
        ThemeManager.set(context, AppTheme.MONO)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, Appearance.effectiveMode(context))

        ThemeManager.set(context, AppTheme.WARM_PAPER)
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, Appearance.effectiveMode(context))
    }

    @Test
    fun `原版主题跟随保存的深浅偏好`() {
        ThemeManager.set(context, AppTheme.CLASSIC)
        Appearance.setMode(context, AppCompatDelegate.MODE_NIGHT_YES)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, Appearance.effectiveMode(context))
        assertTrue(Appearance.isDark(context))

        Appearance.setMode(context, AppCompatDelegate.MODE_NIGHT_NO)
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, Appearance.effectiveMode(context))
        assertFalse(Appearance.isDark(context))
    }

    @Test
    fun `固定主题下点深浅开关切回原版并生效`() {
        ThemeManager.set(context, AppTheme.COSMOS)
        assertEquals(AppTheme.COSMOS, ThemeManager.current(context))

        // 固定深色主题下点日间：应切回原版并应用日间
        Appearance.setMode(context, AppCompatDelegate.MODE_NIGHT_NO)
        assertEquals(AppTheme.CLASSIC, ThemeManager.current(context))
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, Appearance.savedMode(context))
        assertFalse(Appearance.isDark(context))
    }

    @Test
    fun `切换主题后全局模式随新主题重新对齐`() {
        ThemeManager.set(context, AppTheme.CLASSIC)
        Appearance.setMode(context, AppCompatDelegate.MODE_NIGHT_YES)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())

        // 从夜间原版切到浅色固定主题：全局模式应被重新对齐为日间
        ThemeManager.set(context, AppTheme.CELADON)
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.getDefaultNightMode())
    }
}
