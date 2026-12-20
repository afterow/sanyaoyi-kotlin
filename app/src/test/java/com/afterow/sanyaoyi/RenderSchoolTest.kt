package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class RenderSchoolTest {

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
    @Suppress("DEPRECATION")
    fun bookDetail() {
        val ctx = org.robolectric.RuntimeEnvironment.application
        val intent = BookDetailActivity.createIntent(ctx, "渊海子平")
        val activity = Robolectric.buildActivity(BookDetailActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals("渊海子平", activity.findViewById<android.widget.TextView>(R.id.detailName).text.toString())
        org.junit.Assert.assertEquals("[宋]徐大升", activity.findViewById<android.widget.TextView>(R.id.detailAuthor).text.toString())
        org.junit.Assert.assertEquals("6.1万", activity.findViewById<android.widget.TextView>(R.id.detailWords).text.toString())
        shot(activity.window.decorView, "school_detail")
    }
    @Test
    fun school() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        val bottomNav = activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
        bottomNav.selectedItemId = R.id.nav_school
        shadowOf(Looper.getMainLooper()).idle()
        // 让 RecyclerView 完成布局
        val rv = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.bookList)
        shadowOf(Looper.getMainLooper()).idle()
        println("bookList items: ${rv?.adapter?.itemCount}")
        org.junit.Assert.assertEquals(34, rv?.adapter?.itemCount)
        shot(activity.window.decorView, "school_books")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun schoolNight() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_school
        shadowOf(Looper.getMainLooper()).idle()
        val rv = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.bookList)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(34, rv?.adapter?.itemCount)
        shot(activity.window.decorView, "school_books_night")
    }

    @Test
    fun 五类分类切换显示对应书单() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_school
        shadowOf(Looper.getMainLooper()).idle()
        val catRow = activity.findViewById<android.view.ViewGroup>(R.id.categoryRow)
        val rv = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.bookList)
        // categoryRow 5 个子项：山医命相卜（据正文核查后：山44/医45/命34/相45/卜49）
        org.junit.Assert.assertEquals(5, catRow.childCount)
        org.junit.Assert.assertEquals(34, rv.adapter?.itemCount)
        // 切到「医」-> 45 本
        catRow.getChildAt(1).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(45, rv.adapter?.itemCount)
        // 切到「卜」-> 49 本
        catRow.getChildAt(4).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(49, rv.adapter?.itemCount)
        // 切到「山」-> 44 本
        catRow.getChildAt(0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(44, rv.adapter?.itemCount)
        shot(activity.window.decorView, "school_shan")
    }

    @Test
    fun sealOpensVerifyCalendar() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_school
        shadowOf(Looper.getMainLooper()).idle()
        val pageSeal = activity.findViewById<View>(R.id.pageSeal)
        org.junit.Assert.assertNotNull("学堂刊头应有小篆闲章", pageSeal)
        pageSeal.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val started = shadowOf(activity).nextStartedActivity
        org.junit.Assert.assertNotNull("点击印章应启动 Activity", started)
        org.junit.Assert.assertEquals(
            VerifyCalendarActivity::class.java.name,
            started?.component?.className
        )
        org.junit.Assert.assertNull("底部节气卡应已移除", activity.findViewById<View>(R.id.termEntry))
    }
}
