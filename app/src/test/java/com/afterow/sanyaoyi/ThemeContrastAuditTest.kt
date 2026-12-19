package com.afterow.sanyaoyi

import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.utils.ContrastAudit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 主题对比度自动审计：防止再出现「夜间九爻看不清」这类配色退化。
 *
 * 校验各主题关键前景/背景色对达到 WCAG AA：
 * - 主文字 appText 对 appBg：正文阈值 4.5
 * - 次级文字 appText2 对 appBg：正文阈值 4.5
 * - 卦盘文字 appText 对 guaPaper：正文阈值 4.5（九爻/小成图盘面）
 *
 * 依据：修复前九爻普通位用 appText2（夜间 #98989D）在深灰卦盘上对比度不足，
 * 虽 appText2 对 appBg 达标，但卦盘背景 guaPaper 与 appBg 不同，需单独校验。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeContrastAuditTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun color(theme: AppTheme, attr: Int): Int = ThemeManager.colorOf(context, theme, attr)

    private fun audit(theme: AppTheme) {
        val bg = color(theme, R.attr.appBg)
        val paper = color(theme, R.attr.guaPaper)
        val text = color(theme, R.attr.appText)
        val text2 = color(theme, R.attr.appText2)

        val rTextBg = ContrastAudit.ratio(text, bg)
        val rText2Bg = ContrastAudit.ratio(text2, bg)
        val rTextPaper = ContrastAudit.ratio(text, paper)

        assertTrue("${theme.label} 主文字/背景对比度 $rTextBg 应≥${ContrastAudit.AA_NORMAL}",
            rTextBg >= ContrastAudit.AA_NORMAL)
        assertTrue("${theme.label} 次级文字/背景对比度 $rText2Bg 应≥${ContrastAudit.AA_NORMAL}",
            rText2Bg >= ContrastAudit.AA_NORMAL)
        assertTrue("${theme.label} 卦盘文字/纸面对比度 $rTextPaper 应≥${ContrastAudit.AA_NORMAL}",
            rTextPaper >= ContrastAudit.AA_NORMAL)
    }

    @Test
    fun `原版浅色主题对比度达标`() {
        RuntimeEnvironment.setQualifiers("notnight")
        audit(AppTheme.CLASSIC)
    }

    @Test
    fun `原版夜间主题对比度达标`() {
        RuntimeEnvironment.setQualifiers("night")
        audit(AppTheme.CLASSIC)
        RuntimeEnvironment.setQualifiers("notnight")
    }

    @Test
    fun `五套固定主题对比度达标`() {
        listOf(
            AppTheme.WARM_PAPER, AppTheme.CELADON, AppTheme.VERMILION,
            AppTheme.COSMOS, AppTheme.MONO
        ).forEach { audit(it) }
    }

    @Test
    fun `对比度计算本身正确`() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        assertEquals(21.0, ContrastAudit.ratio(black, white), 0.01)
        assertEquals(1.0, ContrastAudit.ratio(black, black), 0.01)
    }

}
