package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 外观与排盘：原「我的」页四张卡收成一页后的样张与开关行为。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class AppearanceShotsTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private fun shot(view: View, name: String) {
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
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        Shots.write(bmp, name)
    }

    @Test
    fun 日间截图() {
        val activity = Robolectric.buildActivity(AppearanceActivity::class.java).setup().get()
        shot(activity.window.decorView, "56_appearance")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun 夜间截图() {
        val activity = Robolectric.buildActivity(AppearanceActivity::class.java).setup().get()
        shot(activity.window.decorView, "57_appearance_night")
    }

    @Test
    fun 四个入口都在且副标题有值() {
        val activity = Robolectric.buildActivity(AppearanceActivity::class.java).setup().get()
        assertTrue("主题副标题为空", activity.findViewById<android.widget.TextView>(R.id.themeSummary).text.isNotBlank())
        assertTrue("印章副标题为空", activity.findViewById<android.widget.TextView>(R.id.sealSummary).text.isNotBlank())
        assertTrue("排盘副标题为空", activity.findViewById<android.widget.TextView>(R.id.paipanSummary).text.isNotBlank())
        assertTrue("深浅色副标题为空", activity.findViewById<android.widget.TextView>(R.id.darkSummary).text.isNotBlank())
    }

    @Test
    fun 点深浅色行会翻转深浅色() {
        val activity = Robolectric.buildActivity(AppearanceActivity::class.java).setup().get()
        val before = Appearance.isDark(activity)
        activity.findViewById<View>(R.id.darkRow).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("点一下应翻转深浅色", !before, Appearance.isDark(activity))
        val icon = activity.findViewById<android.widget.TextView>(R.id.darkToggle).text.toString()
        assertEquals(if (before) "☀" else "☾", icon)
    }
}
