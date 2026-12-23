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
 * 排盘过程示意的截图：三个体系逐步骤渲染，供人工核对排版与动画终态。
 *
 * 复用项目 Robolectric 原生渲染 + 手动 measure/layout + view.draw(Canvas) 方案。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class PaipanDemoScreenshotTest {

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

    private fun runOne(system: Int, prefix: String, steps: Int) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = PaipanDemoActivity.createIntent(ctx, system)
        val activity = Robolectric.buildActivity(PaipanDemoActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        for (i in 0 until steps) {
            shot(activity.window.decorView, "${prefix}_${i + 1}")
            if (i < steps - 1) {
                activity.findViewById<View>(R.id.paipanNext).performClick()
                shadowOf(Looper.getMainLooper()).idle()
                // 等过渡动画走完再截终态
                Thread.sleep(700)
                shadowOf(Looper.getMainLooper()).idle()
            }
        }
        activity.finish()
    }

    @Test
    fun sanSteps() = runOne(0, "paipan_demo_san", 5)

    @Test
    fun jiuSteps() = runOne(1, "paipan_demo_jiu", 4)

    @Test
    fun xiaoSteps() = runOne(2, "paipan_demo_xiao", 6)
}
