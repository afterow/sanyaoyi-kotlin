package com.afterow.sanyaoyi

import android.os.Looper
import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * 卦象 / 命盘预览页要躲开系统栏。
 *
 * 背景：低分辨率机型用三大金刚键时，导航栏高度占掉屏幕底部一条，
 * 而预览页底部就是「保存到相册 / 系统分享」，原先只处理了状态栏，
 * 结果按钮被导航栏压住一半。这里守两条：
 * 1) 导航栏 inset 落到 root 的底部 padding 上，按钮整体上移；
 * 2) 再次分发 insets 不会把空白越叠越大（浮窗、分屏来回切）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class, qualifiers = "w360dp-h640dp-mdpi")
class SharePreviewInsetsTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun openPreview(): BaziSharePreviewActivity {
        val fake = File(context.cacheDir, "preview_placeholder.png")
        if (!fake.exists()) fake.writeBytes(ByteArray(0))
        val intent = BaziSharePreviewActivity.createIntent(
            context,
            fake.absolutePath,
            "卦象预览",
            "三爻易卦象",
            "分享卦象"
        )
        val activity = Robolectric.buildActivity(BaziSharePreviewActivity::class.java, intent)
            .setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    private fun insets(statusTop: Int, navBottom: Int): WindowInsetsCompat =
        WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusTop, 0, 0))
            .setInsets(
                WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, navBottom)
            )
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, statusTop, 0, navBottom))
            .build()

    /** 三大金刚键（导航栏 48dp ≈ 96px@mdpi）下，底部按钮条要整体让出导航栏高度 */
    @Test
    fun navigationBarPushesBottomButtonsUp() {
        val activity = openPreview()
        val root = (activity.findViewById<View>(android.R.id.content) as android.view.ViewGroup).getChildAt(0)
        val baseBottom = root.paddingBottom
        val baseTop = root.paddingTop

        ViewCompat.dispatchApplyWindowInsets(root, insets(24, 96))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("状态栏高度应加到顶部 padding", baseTop + 24, root.paddingTop)
        assertEquals("导航栏高度应加到底部 padding", baseBottom + 96, root.paddingBottom)

        activity.finish()
    }

    /** 分屏 / 浮窗回来会再分发一次 insets，空白不能累加 */
    @Test
    fun repeatedInsetsDoNotAccumulate() {
        val activity = openPreview()
        val root = (activity.findViewById<View>(android.R.id.content) as android.view.ViewGroup).getChildAt(0)
        val baseBottom = root.paddingBottom

        repeat(3) { ViewCompat.dispatchApplyWindowInsets(root, insets(24, 96)) }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("重复分发不应累加底部空白", baseBottom + 96, root.paddingBottom)
        activity.finish()
    }

    /** 底部两个按钮在让出导航栏后仍留在可见区域内 */
    @Test
    fun bottomButtonsStayInsideContent() {
        val activity = openPreview()
        val root = (activity.findViewById<View>(android.R.id.content) as android.view.ViewGroup).getChildAt(0)
        ViewCompat.dispatchApplyWindowInsets(root, insets(24, 96))
        shadowOf(Looper.getMainLooper()).idle()

        val content = activity.findViewById<View>(android.R.id.content) as android.view.ViewGroup
        val width = 360
        val height = 640
        content.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        content.layout(0, 0, width, height)

        val buttons = collectButtons(content, height)
        assertTrue("应能找到底部按钮", buttons.isNotEmpty())
        buttons.forEach { b ->
            assertTrue(
                "按钮底边 ${b.bottom} 应落在让出导航栏后的 ${height - 96} 之上",
                b.bottom <= height - 96
            )
        }
        activity.finish()
    }

    /** 收集底部「保存到相册 / 系统分享」两个按钮 */
    private fun collectButtons(root: View, height: Int): List<View> {
        val out = mutableListOf<View>()
        fun walk(v: View) {
            if (v is android.widget.TextView) {
                // 底部按钮是代码里 new 出来的 TextView，没有 id，只能认文案
                val text = v.text?.toString().orEmpty()
                if (text == "保存到相册" || text == "系统分享") out += v
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(root)
        return out
    }
}
