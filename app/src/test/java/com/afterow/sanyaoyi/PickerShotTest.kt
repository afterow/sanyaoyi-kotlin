package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

/**
 * 时间选择器（紫垣风格）真实渲染截图：日间 + 夜间。
 * 用 Robolectric NATIVE 图形模式把真实的 View 绘制成 PNG。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PickerShotTest {

    private val widthPx = 1233

    private fun shot(view: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        val out = File(dir, "$name.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT_SAVED ${out.absolutePath}  ${view.width}x${view.height}")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
    fun pickerDay() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Appearance.setMode(ctx, androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO)
        val dialog = com.afterow.sanyaoyi.widgets.DateTimePickerDialog(
            ctx, LocalDateTime.of(2026, 12, 18, 0, 0)
        ) { }
        dialog.show()
        shadowOf(Looper.getMainLooper()).idle()
        val content = dialog.window!!.decorView
        shot(content, "picker_day")
        dialog.dismiss()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
    fun pickerNight() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Appearance.setMode(ctx, androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES)
        val dialog = com.afterow.sanyaoyi.widgets.DateTimePickerDialog(
            ctx, LocalDateTime.of(2026, 12, 18, 0, 0)
        ) { }
        dialog.show()
        shadowOf(Looper.getMainLooper()).idle()
        val content = dialog.window!!.decorView
        shot(content, "picker_night")
        dialog.dismiss()
    }
}
