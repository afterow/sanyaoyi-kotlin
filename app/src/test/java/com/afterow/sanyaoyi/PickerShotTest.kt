package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.testing.Shots
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.experimental.categories.Category
import com.afterow.sanyaoyi.testing.ScreenshotTest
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
 *
 * 注意：日夜模式只写 appearance/night_mode 偏好（Appearance.isDark 读取它），
 * 不调用 Appearance.setMode —— 后者会 setDefaultNightMode 触发全局 Activity.recreate，
 * 其遗留的 recreate runnable 在 idle() 时会抛出同步屏障 token 异常。
 * 同时不调用 dialog.dismiss() —— NATIVE 模式下 dismiss 的 ViewRootImpl 拆窗同样会触发该异常。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class PickerShotTest {

    private fun setNightPref(night: Boolean) {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("appearance", Context.MODE_PRIVATE)
            .edit()
            .putInt("night_mode", if (night)
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO)
            .commit()
    }

    private fun shot(view: View, name: String) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        // 按当前 qualifiers 的屏幕宽度出图，窄屏用例才能真的窄（w411dp-xxhdpi=1233px，w320dp=960px）
        val widthPx = view.context.resources.displayMetrics.widthPixels
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = Shots.write(bmp, name)
        println("SHOT_SAVED ${out?.absolutePath}  ${view.width}x${view.height}")
    }

    @Test
    fun pickerDay() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        setNightPref(false)
        val dialog = com.afterow.sanyaoyi.widgets.DateTimePickerDialog(
            ctx, LocalDateTime.of(2026, 12, 18, 0, 0)
        ) { }
        dialog.show()
        shadowOf(Looper.getMainLooper()).idle()
        shot(dialog.window!!.decorView, "picker_day")
    }

    @Test
    fun pickerNight() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        setNightPref(true)
        val dialog = com.afterow.sanyaoyi.widgets.DateTimePickerDialog(
            ctx, LocalDateTime.of(2026, 12, 18, 0, 0)
        ) { }
        dialog.show()
        shadowOf(Looper.getMainLooper()).idle()
        shot(dialog.window!!.decorView, "picker_night")
    }

    /** 窄屏回归：真实机型 844×1920 上报过「确定按钮看不见」，这里按 320dp 宽出样张 */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun pickerNarrow() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        setNightPref(false)
        val dialog = com.afterow.sanyaoyi.widgets.DateTimePickerDialog(
            ctx, LocalDateTime.of(2026, 12, 29, 0, 0)
        ) { }
        dialog.show()
        shadowOf(Looper.getMainLooper()).idle()
        shot(dialog.window!!.decorView, "picker_narrow")
    }
}
