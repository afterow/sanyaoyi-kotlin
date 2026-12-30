package com.afterow.sanyaoyi

import android.os.Looper
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.GuaGlyphPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * 卦符入口的回归测试：首页只留文字，排盘页点中央四卦切形态。
 *
 * 背景：卦符能力最初挂在首页标题上（标题上方还多排了一行八卦），点标题切换；
 * 现已改为「首页不显示卦符、排盘十二宫中央四卦点按切换」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class, qualifiers = "w411dp-h914dp-xxhdpi")
class GuaGlyphInteractionTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After
    fun restoreDefault() {
        GuaGlyphPrefs.setMode(context, GuaGlyphPrefs.MODE_TEXT_SYMBOL)
        GuaGlyphPrefs.setElementColorEnabled(context, true)
    }

    /** 首页无论偏好停在哪一档，标题都只是「三爻易」，且全页不出现八卦字符 */
    @Test
    fun homeShowsTitleTextOnly() {
        intArrayOf(GuaGlyphPrefs.MODE_TEXT, GuaGlyphPrefs.MODE_TEXT_SYMBOL, GuaGlyphPrefs.MODE_SYMBOL)
            .forEach { m ->
                GuaGlyphPrefs.setMode(context, m)
                val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
                shadowOf(Looper.getMainLooper()).idle()

                assertEquals(
                    "偏好为 ${GuaGlyphPrefs.label(m)} 时标题仍应是文字",
                    "三爻易",
                    activity.findViewById<TextView>(R.id.appTitle).text.toString()
                )
                val texts = collectTexts(activity.window.decorView)
                assertFalse("首页不应出现八卦符号：$texts", texts.any { t -> isTrigram(t) })

                activity.finish()
                shadowOf(Looper.getMainLooper()).idle()
            }
    }

    /** 点一次中央四卦换一档：文字 + 卦符 → 仅卦符 → 文字，并写回偏好 */
    @Test
    fun centerFourGuaTapCyclesGlyphMode() {
        GuaGlyphPrefs.setMode(context, GuaGlyphPrefs.MODE_TEXT_SYMBOL)
        val activity = openRealPaipan()
        val cell = activity.findViewById<TextView>(R.id.manGua)

        assertTrue("中央四卦应可点", cell.hasOnClickListeners())
        assertTrue("默认态应显示卦名 + 卦符", isTrigram(cell.text.toString()))
        val guaName = cell.text.toString().substringBefore("\n")

        cell.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("点一次应切到仅卦符", GuaGlyphPrefs.MODE_SYMBOL, GuaGlyphPrefs.mode(context))
        assertEquals("仅卦符态下格子只余卦符", 1, cell.text.length)

        cell.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("再点应切到纯文字", GuaGlyphPrefs.MODE_TEXT, GuaGlyphPrefs.mode(context))
        assertEquals("纯文字态下格子只余卦名", guaName, cell.text.toString())
        // 字号要回到基线（17sp，xxhdpi 下 51px），而不是停在放大后的状态
        assertEquals(51f, cell.textSize, 1f)

        cell.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            "第三次应回到文字 + 卦符",
            GuaGlyphPrefs.MODE_TEXT_SYMBOL,
            GuaGlyphPrefs.mode(context)
        )
        assertEquals(51f, cell.textSize, 1f)

        activity.finish()
    }

    private fun openRealPaipan(): DivinationActivity {
        val intent = DivinationActivity.createIntent(
            context,
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            dateTime = LocalDateTime.of(2026, 12, 29, 9, 17),
            jiuyaoCodes = listOf(5, 6, 4)
        )
        val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    /** 收集整棵视图树里所有可见 TextView 的文案，用于「整页不含八卦字符」这类断言 */
    private fun collectTexts(view: android.view.View): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: android.view.View) {
            if (v is TextView && v.visibility == android.view.View.VISIBLE) {
                v.text?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(view)
        return out
    }

    private fun isTrigram(s: String): Boolean =
        s.any { it in '\u2630'..'\u2637' } // ☰ … ☷
}
