package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.experimental.categories.Category
import com.afterow.sanyaoyi.testing.ScreenshotTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.afterow.sanyaoyi.widgets.HexagramGlyphView
import java.io.File

/**
 * 手选页「点击排盘」交互截图（人工审核 A+B 改造效果）。
 *
 * 模拟真实点击链路：点卦象控件选「艮」→ 点上爻动爻 → 点排盘 → 截排盘页，
 * 直观核验手选卦不再上下颠倒（艮变坤应正确显示，而非震变坤）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class SelectDivinateScreenshotTest {

    private val widthPx = 1233
    private val heightPx = 2742
    // 输出目录必须相对项目根且可写：CI runner 上没有 /workspace，写死绝对路径会 FileNotFoundException。
    // 用 build/ 下的目录，本地与 CI 均可写，且被 gitignore，不污染版本库。
    private val outDir = File(System.getProperty("user.dir"), "build/screenshots/select-divinate")

    private fun shot(view: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        val bmp = Bitmap.createBitmap(
            view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        bmp.eraseColor(android.graphics.Color.WHITE)
        view.draw(Canvas(bmp))
        outDir.mkdirs()
        val f = File(outDir, "$name.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved ${f.absolutePath} (${view.width}x${view.height})")
    }

    private fun layoutDecor(activity: android.app.Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun clickSelectThenDivinate() {
        // 1. 启动手选页并排版
        val sel = Robolectric.buildActivity(SelectActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        layoutDecor(sel)

        // 2. 真实点击卦象控件屏幕最上行（上爻）→ 数据索引 2 翻转 → 艮 [0,0,1]
        val glyph = sel.findViewById<HexagramGlyphView>(R.id.yaoGlyph)
        val rowH = glyph.height.toFloat() / 3
        val x = glyph.width / 2f
        val yTop = rowH * 0 + rowH / 2f
        glyph.dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, yTop, 0)
        )
        glyph.dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, x, yTop, 0)
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(0, 0, 1), glyph.lines) // 艮：上爻阳、中下阴

        // 3. 点最上动爻按钮 dongyao1（数据索引 2，上爻动）→ 艮上爻动变坤
        sel.findViewById<Button>(R.id.dongyao1).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        // 4. 截图手选页（已选艮、上爻动）
        shot(sel.window.decorView, "01_手选页_艮上爻动")

        // 5. 点「开始排盘」，捕获启动的 Intent 并断言参数
        sel.findViewById<Button>(R.id.anl1).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val started = shadowOf(sel).nextStartedActivity
        assertNotNull(started)
        assertEquals("0,0,1", started.getStringExtra(DivinationActivity.EXTRA_LIST_DATA))
        assertEquals("2", started.getStringExtra(DivinationActivity.EXTRA_YAOBIAN_LIST))

        // 6. 用捕获的 Intent 启动排盘页并截图（页面一：本卦艮 / 变卦坤）
        val div = Robolectric.buildActivity(DivinationActivity::class.java, started).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val vp = div.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.viewPager)
        vp.setCurrentItem(0, false)
        shadowOf(Looper.getMainLooper()).idle()
        layoutDecor(div)
        shot(div.window.decorView, "02_排盘页_艮变坤_页面一")
    }
}
