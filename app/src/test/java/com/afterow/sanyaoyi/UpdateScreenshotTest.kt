package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.fragment.app.FragmentActivity
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import com.afterow.sanyaoyi.update.UpdateInfo
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 应用内更新的界面样张：关于页新增的两行设置、更新弹层的三种状态。
 * 只渲染界面，不发网络请求（数据由 [UpdateInfo] 注入）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class UpdateScreenshotTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private val info = UpdateInfo(
        version = "1.22.0",
        apkName = "sanyao-1.22.0.apk",
        sizeBytes = 13_048_576,
        md5 = "9f2c41ab77de0c5f3a8b6d41e0c9b7a2",
        sha256 = "3c1f9a0b7d2e48f5a6c1b0e9d8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9",
        notes = "· 应用内更新：从 GitHub 或其镜像下载安装包\n· 安装前校验 SHA-256 与签名证书指纹\n· 启动发现新版本时提醒，可忽略此版本\n· 关于页可开关自动检查、切换下载源",
        urls = listOf("https://github.com/afterow/sanyaoyi-kotlin/releases/download/v1.22.0/sanyao-1.22.0.apk"),
        digestSource = "Release 正文"
    )

    private fun shot(view: View, name: String, fullHeight: Boolean) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        val heightSpec = if (fullHeight) {
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        } else {
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST)
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), heightSpec)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        view.draw(Canvas(bmp))
        Shots.write(bmp, name)
        bmp.recycle()
    }

    @Test
    fun aboutUpdateRows() {
        val activity = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "about_update", fullHeight = true)
    }

    @Test
    fun updateSheetReady() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val sheet = UpdateSheet.forPreview(info)
        sheet.show(activity.supportFragmentManager, "preview-ready")
        shadowOf(Looper.getMainLooper()).idle()
        sheet.render(UpdateSheet.State.Ready)
        shot(sheet.requireView(), "update_sheet_ready", fullHeight = false)
    }

    @Test
    fun updateSheetDownloading() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val sheet = UpdateSheet.forPreview(info)
        sheet.show(activity.supportFragmentManager, "preview-download")
        shadowOf(Looper.getMainLooper()).idle()
        sheet.render(UpdateSheet.State.Downloading(46))
        shot(sheet.requireView(), "update_sheet_downloading", fullHeight = false)
    }
}
