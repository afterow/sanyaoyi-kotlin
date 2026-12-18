package com.afterow.sanyaoyi

import android.app.Application
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 回归测试：AppColors 按 uiMode 的颜色缓存失效。
 *
 * AppColors.c() 是全局取色入口（139 处在自定义 View.onDraw / Adapter.onBind 中调用），
 * 同一资源在日/夜主题下色值不同。缓存若未按 uiMode 失效，切换深色模式后界面仍显示
 * 日间色，属于用户可感知的换肤退化。NightColorsTest 只校验色值资源本身，
 * 并未经过 AppColors.c() 的缓存路径，因此此前该逻辑零覆盖。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppColorsCacheTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `日夜切换后单个已缓存颜色刷新为夜间色值`() {
        val c = app()
        RuntimeEnvironment.setQualifiers("notnight")
        AppColors.init(c)

        val dayExpected = ContextCompat.getColor(c, R.color.app_bg)
        assertEquals("日间首次取色应等于资源色值", dayExpected, AppColors.c(R.color.app_bg))

        RuntimeEnvironment.setQualifiers("night")
        val nightExpected = ContextCompat.getColor(c, R.color.app_bg)
        assertTrue("前置条件：app_bg 日夜色值应不同", dayExpected != nightExpected)
        assertEquals(
            "切换夜间后缓存必须失效并返回夜间色值",
            nightExpected,
            AppColors.c(R.color.app_bg)
        )
    }

    @Test
    fun `日夜切换后多个已缓存颜色整体刷新`() {
        val c = app()
        RuntimeEnvironment.setQualifiers("notnight")
        AppColors.init(c)

        val ids = intArrayOf(R.color.app_bg, R.color.cfg_ink, R.color.school_paper)
        val dayValues = ids.map { AppColors.c(it) }

        RuntimeEnvironment.setQualifiers("night")
        val nightExpected = ids.map { ContextCompat.getColor(c, it) }
        val nightActual = ids.map { AppColors.c(it) }

        assertFalse("前置条件：至少一色日夜不同", dayValues == nightExpected)
        assertEquals("切换主题后所有已缓存色值都应刷新", nightExpected, nightActual)
    }

    @Test
    fun `切回日间后再次取色恢复日间色值`() {
        val c = app()
        RuntimeEnvironment.setQualifiers("night")
        AppColors.init(c)
        val nightValue = AppColors.c(R.color.cfg_paper)

        RuntimeEnvironment.setQualifiers("notnight")
        val dayExpected = ContextCompat.getColor(c, R.color.cfg_paper)
        assertTrue("前置条件：cfg_paper 日夜色值应不同", nightValue != dayExpected)
        assertEquals("切回日间后应恢复日间色值", dayExpected, AppColors.c(R.color.cfg_paper))
    }
}
