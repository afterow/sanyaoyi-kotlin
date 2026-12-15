package com.afterow.sanyaoyi

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 深色模式适配回归：学堂/AI 弹层的文字色在夜间必须是浅色，背景色必须是深色。
 * 防止以后有人只改了日间 colors.xml、漏改 values-night 导致夜间黑字黑底。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
class NightColorsTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Context>()

    private fun luminance(colorInt: Int): Float {
        val r = android.graphics.Color.red(colorInt) / 255f
        val g = android.graphics.Color.green(colorInt) / 255f
        val b = android.graphics.Color.blue(colorInt) / 255f
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    @Test
    fun `学堂文字夜间为浅色背景为深色`() {
        val c = ctx()
        val ink = ContextCompat.getColor(c, R.color.school_ink)
        val ink2 = ContextCompat.getColor(c, R.color.school_ink_2)
        val paper = ContextCompat.getColor(c, R.color.school_paper)
        assertTrue("school_ink 夜间应为浅字", luminance(ink) > 0.7f)
        assertTrue("school_ink_2 夜间应为中浅字", luminance(ink2) > 0.5f)
        assertTrue("school_paper 夜间应为深底", luminance(paper) < 0.2f)
    }

    @Test
    fun `AI弹层配置文字夜间为浅色`() {
        val c = ctx()
        val ink = ContextCompat.getColor(c, R.color.cfg_ink)
        val ink2 = ContextCompat.getColor(c, R.color.cfg_ink_2)
        val ink3 = ContextCompat.getColor(c, R.color.cfg_ink_3)
        assertTrue("cfg_ink 夜间应为浅字", luminance(ink) > 0.7f)
        assertTrue("cfg_ink_2 夜间应为中浅字", luminance(ink2) > 0.5f)
        assertTrue("cfg_ink_3 夜间应为中字", luminance(ink3) > 0.35f)
    }

    @Test
    fun `应验按钮与输入框夜间为深色`() {
        val c = ctx()
        val input = ContextCompat.getColor(c, R.color.verify_input_bg)
        val off = ContextCompat.getColor(c, R.color.verify_off_bg)
        val yes = ContextCompat.getColor(c, R.color.verify_yes_bg)
        assertTrue("输入框夜间应为深底", luminance(input) < 0.25f)
        assertTrue("未选按钮夜间应为深底", luminance(off) < 0.2f)
        assertTrue("已应验按钮夜间应为深底", luminance(yes) < 0.25f)
    }

    @Test
    fun `书架隔板夜间为深木色`() {
        val c = ctx()
        val wood = ContextCompat.getColor(c, R.color.shelf_wood_mid)
        assertTrue("隔板夜间应为深色", luminance(wood) < 0.3f)
    }
}
