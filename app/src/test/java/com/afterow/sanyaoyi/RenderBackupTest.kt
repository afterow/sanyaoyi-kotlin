package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.experimental.categories.Category
import com.afterow.sanyaoyi.testing.ScreenshotTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 数据备份功能页面截图：备份页 + 「我的」页入口 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class RenderBackupTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private fun shot(view: View, name: String) {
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
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved ${File(dir, "$name.png").absolutePath}")
    }

    @Test
    fun backupPages() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // 1) 数据备份页（填一份示例 WebDAV 配置，便于看到完整表单）
        com.afterow.sanyaoyi.data.WebDavConfig.save(
            context, "https://dav.example.com/backup", "myuser", "mypassword", ""
        )
        val backup = Robolectric.buildActivity(BackupActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(backup.window.decorView, "backup_01_page")

        // 2) 「我的」页：切到 profile 页签，展示新增的数据备份入口卡片
        val home = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        home.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_profile
        shadowOf(Looper.getMainLooper()).idle()
        shot(home.window.decorView, "backup_02_profile_entry")
    }
}
