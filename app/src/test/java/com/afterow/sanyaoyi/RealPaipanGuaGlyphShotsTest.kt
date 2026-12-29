package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * 真实排盘页（DivinationActivity 第一屏十二宫）中央四卦在三种卦符形态下的样张。
 *
 * 与 [PaipanGuaGlyphShotsTest] 的演示盘不同，这里走的是真实记录入口：
 * Intent 传三爻与动爻，Page1Fragment 计算后落格。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = SanyaoApp::class, qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class RealPaipanGuaGlyphShotsTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val widthPx = 1233
    private val heightPx = 2742

    private fun shot(view: View, name: String) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        view.draw(Canvas(bmp))
        Shots.write(bmp, name)
        bmp.recycle()
    }

    /** 打开真实排盘页第一屏（十二宫）截图；mode 为 GuaGlyphPrefs 的三态值 */
    private fun shotRealPaipan(mode: Int, name: String) {
        val prefs = context.getSharedPreferences("gua_glyph", android.content.Context.MODE_PRIVATE)
        prefs.edit().putInt("mode", mode).commit()
        val intent = DivinationActivity.createIntent(
            context,
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            dateTime = LocalDateTime.of(2026, 12, 29, 9, 17),
            jiuyaoCodes = listOf(5, 6, 4)
        )
        val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, name)
        activity.finish()
        shadowOf(Looper.getMainLooper()).idle()
        // 复位成默认，避免影响其它用例
        prefs.edit().putInt("mode", 1).commit()
    }

    @Test
    fun textSymbol() = shotRealPaipan(1, "65_paipan_real_glyph")

    @Test
    fun symbolOnly() = shotRealPaipan(2, "66_paipan_real_glyph_only")

    @Test
    fun textOnly() = shotRealPaipan(0, "67_paipan_real_text")

    /** 五行上色：中央四卦按乾兑金/离火/震巽木/坎水/艮坤土着色 */
    @Test
    fun elementColored() {
        val prefs = context.getSharedPreferences("gua_glyph", android.content.Context.MODE_PRIVATE)
        prefs.edit().putInt("mode", 1).putBoolean("element_color", true).commit()
        val intent = DivinationActivity.createIntent(
            context,
            lines = listOf(1, 0, 1),
            changingLines = listOf(1),
            dateTime = LocalDateTime.of(2026, 12, 29, 9, 17),
            jiuyaoCodes = listOf(5, 6, 4)
        )
        val activity = Robolectric.buildActivity(DivinationActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "68_paipan_real_color")
        activity.finish()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
