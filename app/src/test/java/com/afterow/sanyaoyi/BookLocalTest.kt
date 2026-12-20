package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.BookCatalog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 学堂本地古籍：assets 正文完整性 + 目录解析 + 阅读页离线渲染 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class BookLocalTest {

    @Test
    fun `217本内置正文可读且非空`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val locals = BookCatalog.all
        assertTrue("应有217本古籍", locals.size == 217)
        locals.forEach { book ->
            val text = BookCatalog.readText(ctx, book.localText)
            assertTrue("${book.name}正文非空", text.length > 1000)
            assertFalse("${book.name}不含外站链接", text.contains("yxbug.cn") || text.contains("http://"))
        }
    }

    @Test
    fun `五大分类数量与标记`() {
        assertTrue("山医命相卜五类", BookCatalog.categories == listOf("山", "医", "命", "相", "卜"))
        // 据正文逐本核查后：太玄经「山」→「卜」；命类删8本非术数书（儒家理学/杂家/农候/斋醮）
        // 3 本星占按用户要求恢复并归入「卜」。最终：山44/医45/命34/相45/卜49，总计217本
        val expected = mapOf("山" to 44, "医" to 45, "命" to 34, "相" to 45, "卜" to 49)
        BookCatalog.categories.forEach { cat ->
            val books = BookCatalog.forCategory(cat)
            assertTrue("$cat 分类应有 ${expected[cat]} 本，实际 ${books.size}", books.size == expected[cat])
            assertTrue("$cat 分类书籍均标记正确", books.all { it.category == cat })
        }
        assertEquals("总数应为217本", 217, BookCatalog.all.size)
        assertTrue("太玄经应归入卜", BookCatalog.find("太玄经")?.category == "卜")
        listOf("太极通书", "通书述解", "琴堂谕俗编", "田家五行", "太上五星七元空常诀").forEach {
            assertTrue("$it 应已删除", BookCatalog.find(it) == null)
        }
        listOf("通占大象历星经", "七曜星辰别行法", "七曜攘灾决").forEach {
            assertTrue("$it 应恢复并归入卜", BookCatalog.find(it)?.category == "卜")
        }
    }

    @Test
    fun `217本封面无损WebP可被BitmapFactory解码且尺寸正确`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        BookCatalog.all.forEach { book ->
            val bmp = ctx.assets.open(book.coverPath).use { BitmapFactory.decodeStream(it) }
            assertTrue("${book.name}封面应可解码(${book.coverPath})", bmp != null)
            assertEquals("${book.name}封面宽度", 343, bmp!!.width)
            assertEquals("${book.name}封面高度", 375, bmp.height)
            assertTrue("${book.name}封面应含透明通道", bmp.hasAlpha())
        }
    }

    @Test
    fun `正文无异常私用区字符与替换符`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        BookCatalog.all.forEach { book ->
            val text = BookCatalog.readText(ctx, book.localText)
            val pua = text.filter { it.code in 0xE000..0xF8FF }
            assertTrue("${book.name}不应含私用区乱码字符(发现${pua.length}个)", pua.isEmpty())
            assertFalse("${book.name}不应含U+FFFD替换符", text.contains('\uFFFD'))
        }
    }

    @Test
    fun `书单不含无原文的死书`() {
        val none = BookCatalog.all.filter { it.localText.isEmpty() }
        assertTrue("不应有空正文书", none.isEmpty())
        // 现代整理类已下架
        assertFalse(BookCatalog.all.any { it.name in setOf("基础知识", "神煞大全", "八字提要", "滴天髓-原文") })
    }

    @Test
    fun `目录解析书名号标题`() {
        val text = "《渊海子平》\n卷首语在此。\n《论　日　为　主》\n正文正文正文。\n《论　月　令》\n更多正文。"
        val toc = BookToc.parse(text)
        assertTrue("应解析出至少2个目录项", toc.size >= 2)
        assertTrue("标题去空格", toc[0].title == "渊海子平" || toc.any { it.title == "论日为主" })
        assertTrue("offset 递增", toc.zipWithNext().all { it.first.offset <= it.second.offset })
    }

    @Test
    fun `目录解析卷次与序号`() {
        val text = "卷一\n甲子乙丑。\n卷二\n丙寅丁卯。\n一、天道\n此为天道正文。\n二、地道\n此为地道正文。"
        val toc = BookToc.parse(text)
        assertTrue("卷次+序号应解析出目录", toc.size >= 3)
    }

    @Test
    fun `renderReader`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = BookReaderActivity.createIntent(ctx, "渊海子平")
        val activity = Robolectric.buildActivity(BookReaderActivity::class.java, intent).setup().get()
        val label = activity.findViewById<TextView>(R.id.readerText)
        // 正文改在 IO 线程解压解析，主线程先从占位文案开始，这里等后台结果回主线程
        awaitReaderText(label)
        assertTrue("阅读页显示本地正文", label.text.toString().contains("渊海子平"))
        assertTrue("正文有内容", label.text.length > 1000)
        assertTrue("目录按钮存在", activity.findViewById<View>(R.id.readerCatalog) != null)
        assertTrue("设置按钮存在", activity.findViewById<View>(R.id.readerSettings) != null)
        shot(activity.window.decorView, "bk_reader")
    }

    @Test
    fun `阅读器菜单默认隐藏且点击中部弹出`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = BookReaderActivity.createIntent(ctx, "渊海子平")
        val activity = Robolectric.buildActivity(BookReaderActivity::class.java, intent).setup().get()
        val top = activity.findViewById<View>(R.id.readerTopBar)
        val bottom = activity.findViewById<View>(R.id.readerBottomBar)
        val scroll = activity.findViewById<View>(R.id.readerScroll)
        assertTrue("初始菜单隐藏", top.visibility == View.GONE && bottom.visibility == View.GONE)
        // 模拟点击屏幕中部（DOWN + UP，位移为 0）
        scroll.measure(1080, 1920); scroll.layout(0, 0, 1080, 1920)
        val down = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_DOWN, 540f, 960f, 0)
        scroll.dispatchTouchEvent(down)
        val up = android.view.MotionEvent.obtain(0, 10, android.view.MotionEvent.ACTION_UP, 540f, 960f, 0)
        scroll.dispatchTouchEvent(up)
        assertTrue("点击中部后菜单显示", top.visibility == View.VISIBLE && bottom.visibility == View.VISIBLE)
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "bk_reader_menu")
    }

    /** 等阅读页后台解压/解析完成、结果回到主线程（Robolectric 主线程队列需手动 idle） */
    private fun awaitReaderText(label: TextView, minLength: Int = 1000, timeoutMs: Long = 8000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (label.text.length >= minLength) return
            Thread.sleep(20)
        }
    }

    private fun shot(view: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2742, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 1233, 2742)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
