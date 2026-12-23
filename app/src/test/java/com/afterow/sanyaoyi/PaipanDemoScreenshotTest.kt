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
    fun jiuSteps() = runOne(1, "paipan_demo_jiu", 5)

    @Test
    fun xiaoSteps() = runOne(2, "paipan_demo_xiao", 6)

    /** 换肤验收：同一套排盘展示在深色「星河」与浅色「宣纸暖棕」下配色各自成立 */
    @Test
    fun themeVariants() {
        shotOne(2, 6, AppTheme.COSMOS, "paipan_demo_xiao_6_cosmos")
        shotOne(0, 2, AppTheme.WARM_PAPER, "paipan_demo_san_2_warm")
        shotOne(1, 5, AppTheme.COSMOS, "paipan_demo_jiu_5_cosmos")
    }

    private fun shotOne(system: Int, targetStep: Int, theme: AppTheme, name: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = ctx.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
        // ThemeManager 持有跨 Application 的 SharedPreferences 缓存，测试里与其解耦，
        // 否则全量单测时前一个测试类的实例会让主题设置读不到
        ThemeManager.javaClass.getDeclaredField("cachedPrefs").apply {
            isAccessible = true
            set(null, prefs)
        }
        // 只改主题 id，不递增 theme_revision：
        // 新 Activity 在 onActivityPreCreated 就能取到目标主题样式，
        // 又不会触发 SanyaoApp.onActivityResumed 的 activity.recreate()（Robolectric 下会与消息队列冲突）
        prefs.edit().putString("theme_id", theme.id).commit()
        val intent = PaipanDemoActivity.createIntent(ctx, system)
        val activity = Robolectric.buildActivity(PaipanDemoActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        repeat(targetStep - 1) {
            activity.findViewById<View>(R.id.paipanNext).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(450)
            shadowOf(Looper.getMainLooper()).idle()
        }
        shot(activity.window.decorView, name)
        activity.finish()
        prefs.edit().putString("theme_id", AppTheme.CLASSIC.id).commit()
    }
}
