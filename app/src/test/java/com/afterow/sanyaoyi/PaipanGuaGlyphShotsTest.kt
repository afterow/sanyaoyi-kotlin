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

/**
 * 排盘演示「十二宫」中央四卦（本卦/变卦/互本/互变）在两种卦符形态下的样张。
 *
 * 三爻体系第 5 步即十二宫 4×4 环盘，中央 2×2 落定四卦，正是「卦符显示」生效的位置。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class PaipanGuaGlyphShotsTest {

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

    /** 走到三爻体系第 5 步（十二宫）再截图；mode 为 GuaGlyphPrefs 的三态值 */
    private fun shotSanGong(mode: Int, name: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = ctx.getSharedPreferences("gua_glyph", android.content.Context.MODE_PRIVATE)
        prefs.edit().putInt("mode", mode).commit()
        val intent = PaipanDemoActivity.createIntent(ctx, 0)
        val activity = Robolectric.buildActivity(PaipanDemoActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        repeat(4) {
            activity.findViewById<View>(R.id.paipanNext).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(600)
            shadowOf(Looper.getMainLooper()).idle()
        }
        shot(activity.window.decorView, name)
        activity.finish()
        // 复位成默认，避免影响其它用例
        prefs.edit().putInt("mode", 1).commit()
    }

    @Test
    fun textSymbol() = shotSanGong(1, "62_paipan_san_glyph")

    @Test
    fun symbolOnly() = shotSanGong(2, "63_paipan_san_glyph_only")

    @Test
    fun textOnly() = shotSanGong(0, "64_paipan_san_text_only")
}
