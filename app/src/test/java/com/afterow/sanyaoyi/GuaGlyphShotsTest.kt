package com.afterow.sanyaoyi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.GuaGlyphPrefs
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import org.junit.After
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 卦符显示三种形态的样张：文字 + 卦符（默认）/ 仅卦符 / 仅文字，外加「外观与排盘」里的新入口。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi", application = SanyaoApp::class)
@Category(ScreenshotTest::class)
class GuaGlyphShotsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val widthPx = 411 * 3
    private val heightPx = 914 * 3

    @After
    fun restoreDefault() {
        GuaGlyphPrefs.setMode(context, GuaGlyphPrefs.MODE_TEXT_SYMBOL)
    }

    private fun capture(view: View, name: String) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, widthPx, heightPx)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        Shots.write(bitmap, name)
    }

    private fun shootHome(mode: Int, name: String) {
        GuaGlyphPrefs.setMode(context, mode)
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        capture(activity.window.decorView, name)
        activity.finish()
    }

    @Test
    fun homeTextPlusGlyph() = shootHome(GuaGlyphPrefs.MODE_TEXT_SYMBOL, "58_home_glyph")

    @Test
    fun homeGlyphOnly() = shootHome(GuaGlyphPrefs.MODE_SYMBOL, "59_home_glyph_only")

    @Test
    fun homeTextOnly() = shootHome(GuaGlyphPrefs.MODE_TEXT, "60_home_text_only")

    @Test
    fun appearanceGlyphRow() {
        GuaGlyphPrefs.setMode(context, GuaGlyphPrefs.MODE_TEXT_SYMBOL)
        val activity = Robolectric.buildActivity(AppearanceActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        capture(activity.window.decorView, "61_appearance_glyph")
        activity.finish()
    }
}
