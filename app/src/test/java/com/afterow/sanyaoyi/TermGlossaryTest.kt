package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.BookCatalog
import com.afterow.sanyaoyi.glossary.Glossary
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import com.afterow.sanyaoyi.utils.ShenSha
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * 「注脚即入口」：盘面术语 → 古籍原文。
 *
 * 三件事要同时成立，缺一不可：
 * 1. 索引覆盖盘面会用到的术语（神煞 / 十神），引文里确实含该术语、书名真实存在；
 * 2. 神煞 / 十神弹窗底部出现「古籍原文」小节，且引文来自本机古籍库；
 * 3. 点进去能精确落到那一段——偏移在阅读器同一套正文坐标系里对得上，并高亮术语。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class TermGlossaryTest {

    private val widthPx = 1233
    private val heightPx = 2742

    @Before
    fun initGlossary() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Glossary.init(ctx)
        ShenSha.init(ctx)
        BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
    }

    @After
    fun resetCompute() {
        BaziViewModel.testComputeDispatcher = null
    }

    /** 盘面上真实会出现的术语：55 个神煞（ShenSha.ALL_NAMES 是全集）+ 10 个十神 */
    private fun panelTerms(): List<String> = ShenSha.ALL_NAMES + Glossary.SHISHEN

    @Test
    fun `索引覆盖盘面术语且引文自洽`() {
        val books = BookCatalog.all.map { it.name }.toSet()
        val terms = panelTerms()
        var covered = 0
        val missing = mutableListOf<String>()
        terms.forEach { term ->
            val sources = Glossary.sources(term)
            if (sources.isEmpty()) {
                missing += term
                return@forEach
            }
            covered++
            sources.forEach { source ->
                assertTrue("$term 的书名应存在于古籍库：${source.book}", books.contains(source.book))
                assertTrue("$term 的偏移应有效：${source.offset}", source.offset > 0)
                // 古籍常省字（「十灵」代「十灵日」），引文里应含实际写法
                val anchor = source.anchor.ifBlank { term }
                assertTrue("$term 的引文应含术语：${source.snippet}", source.snippet.contains(anchor))
                assertTrue("$term 的引文不应为空", source.snippet.length >= 8)
            }
            // 同一本书不重复引两次
            assertEquals("$term 的书目不重复", sources.size, sources.map { it.book }.distinct().size)
        }
        // 盘面 65 个术语（55 神煞 + 10 十神）里，十灵日 / 六秀日 / 正词馆 / 童子煞 / 披麻
        // 在命理类古籍中查无原文（别类书里是别义，不用），索引如实留空、不编造，其余 60 个都有出处
        assertEquals("神煞+十神共 65 个，应覆盖 60 个（5 个原文未见）", 60, covered)
        assertTrue("缺失项应只含已知五条：$missing", missing.size <= 5)
    }

    @Test
    fun `神煞弹窗带古籍原文小节`() {
        val activity = openBazi()
        invoke(activity, "showShenShaDialog", "天乙贵人")
        shadowOf(Looper.getMainLooper()).idle()
        val dialogView = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView
        assertTrue("神煞弹窗应弹出", dialogView != null)
        assertTrue("弹窗应含古籍原文小节", findText(dialogView!!, "古籍原文") != null)
        assertTrue("弹窗应含书名出处", findText(dialogView, "《三命通会》") != null)
        assertTrue("弹窗应提示可跳读", findText(dialogView, "读原文") != null)
        // 弹窗正文区是限高滚动容器，先滚到底，截图才能看到新增的「古籍原文」小节
        scrollToBottom(dialogView)
        shot(dialogView, "glossary_01_shensha_sources")

        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        shadowOf(Looper.getMainLooper()).idle()

        invoke(activity, "showShiShenDialog", "七杀")
        shadowOf(Looper.getMainLooper()).idle()
        val shishenView = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView
        assertTrue("十神弹窗应含古籍原文小节", findText(shishenView!!, "古籍原文") != null)
        scrollToBottom(shishenView)
        shot(shishenView, "glossary_02_shishen_sources")
    }

    @Test
    fun `点出处跳到原文并高亮术语`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val term = "天乙贵人"
        // 取索引里排第一的出处（按「像不像在解释这个词」排过序）
        val source = Glossary.sources(term).first()
        val intent = BookReaderActivity.createIntent(ctx, source.book, source.offset, term)
        val activity = Robolectric.buildActivity(BookReaderActivity::class.java, intent).setup().get()
        val label = activity.findViewById<TextView>(R.id.readerText)
        awaitText(label)

        val full = label.text.toString()
        // 偏移落在同一坐标系：该位置确实就是这个术语（定位函数允许漂移，但此处应精确命中）
        assertTrue(
            "偏移 ${source.offset} 处应是「$term」，实际：${full.substring(source.offset, (source.offset + term.length).coerceAtMost(full.length))}",
            full.startsWith(term, source.offset)
        )

        // 高亮 span 覆盖这段
        val spanned = label.text as Spanned
        val spans = spanned.getSpans(source.offset, source.offset + term.length, BackgroundColorSpan::class.java)
        assertTrue("应高亮命中的术语", spans.isNotEmpty())

        // 已滚到该段，不再停在书首
        val scroll = activity.findViewById<View>(R.id.readerScroll)
        scroll.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        scroll.layout(0, 0, widthPx, heightPx)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("应已离开书首", label.layout == null || label.layout.getLineForOffset(source.offset) == 0)
        shot(activity.window.decorView, "glossary_03_reader_anchor")
    }


    @Test
    fun `术语索引页列出全部收录词并可搜索`() {
        val total = Glossary.termCount()
        assertTrue("索引应至少收录 120 个术语，实际 $total", total >= 120)
        // 不只是神煞十神，命理结构词也要在
        listOf("用神", "日主", "三合", "长生").forEach {
            assertTrue("$it 应被索引收录", Glossary.hasSources(it))
        }

        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val activity = Robolectric.buildActivity(GlossaryActivity::class.java, GlossaryActivity.createIntent(ctx))
            .setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val list = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.glossaryList)
        layoutForShot(list)
        assertTrue("索引页应列出条目", list.adapter?.itemCount ?: 0 >= 20)
        assertTrue("条目数应与索引总数一致", list.adapter?.itemCount == total)
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "glossary_04_term_index")

        // 搜索「驿马」应只剩一条
        activity.findViewById<android.widget.EditText>(R.id.glossarySearch).setText("驿马")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("搜索应精确到 1 条", 1, list.adapter?.itemCount)
        layoutForShot(list)
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "glossary_05_term_search")
    }

    @Test
    fun `命理结构词弹窗只有原文且可跳读`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // 弹窗要用 AppCompat 主题，得挂在一个真实 Activity 上
        val host = Robolectric.buildActivity(BaziActivity::class.java, BaziActivity.createIntent(
            ctx, LocalDateTime.of(2026, 12, 12, 12, 27, 36)
        )).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val ui = BaziUiRenderer(host)
        ui.showTermDialog("用神")
        shadowOf(Looper.getMainLooper()).idle()
        val dialogView = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView
        assertTrue("术语弹窗应弹出", dialogView != null)
        assertTrue("应含古籍原文小节", findText(dialogView!!, "古籍原文") != null)
        assertTrue("应含出处书名", findText(dialogView, "《") != null)
        scrollToBottom(dialogView)
        shot(dialogView, "glossary_06_struct_term")

        // 省字写法的术语（德秀贵人→德秀）也能定位到原文
        val source = Glossary.sources("德秀贵人").first()
        assertEquals("省字出处应记下实际写法", "德秀", source.anchor)
        val intent = BookReaderActivity.createIntent(ctx, source.book, source.offset, source.anchor)
        val reader = Robolectric.buildActivity(BookReaderActivity::class.java, intent).setup().get()
        val label = reader.findViewById<TextView>(R.id.readerText)
        awaitText(label)
        val full = label.text.toString()
        assertTrue("省字偏移应精确命中", full.startsWith("德秀", source.offset))
    }

    /** RecyclerView 在 Robolectric 下不会自己量，手动喂一次尺寸再截图 */
    private fun layoutForShot(list: androidx.recyclerview.widget.RecyclerView) {
        if (list.width > 0 && list.height > 0) return
        val w = widthPx - 40 * 3  // 页面左右各 20dp，取个够宽的值
        list.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx - 400, View.MeasureSpec.EXACTLY)
        )
        list.layout(0, 0, list.measuredWidth, list.measuredHeight)
    }

    // ---------------- 辅助 ----------------

    private fun openBazi(): BaziActivity {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = BaziActivity.createIntent(ctx, LocalDateTime.of(2026, 12, 12, 12, 27, 36))
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    private fun invoke(activity: BaziActivity, method: String, arg: String) {
        BaziActivity::class.java.getDeclaredMethod(method, String::class.java)
            .apply { isAccessible = true }
            .invoke(activity, arg)
    }

    private fun findText(view: View, text: String): View? {        if (view is TextView && view.text?.contains(text) == true) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) findText(view.getChildAt(i), text)?.let { return it }
        }
        return null
    }

    private fun shot(view: View, name: String) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST)
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        Shots.write(bmp, name)
    }

    /** 弹窗正文限高滚动：滚到底，好让截图看到最下面的「古籍原文」小节 */
    private fun scrollToBottom(view: View) {
        val scroll = findScroll(view) ?: return
        val child = scroll.getChildAt(0) ?: return
        if (child.height == 0) {
            scroll.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST)
            )
            scroll.layout(0, 0, scroll.measuredWidth, scroll.measuredHeight)
        }
        scroll.scrollTo(0, (scroll.getChildAt(0).height - scroll.height).coerceAtLeast(0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findScroll(view: View): android.widget.ScrollView? {
        if (view is android.widget.ScrollView) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) findScroll(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun awaitText(label: TextView, minLength: Int = 1000, timeoutMs: Long = 15000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (label.text.length >= minLength) {
                // 定位在 post 里做，多 idle 一轮让它跑完
                shadowOf(Looper.getMainLooper()).idle()
                return
            }
            Thread.sleep(20)
        }
        throw AssertionError("正文加载超时，长度=${label.text.length}")
    }

    /** 神煞顺序表在 utils 包内为 internal，测试同模块可直接访问 */
    private object ShenShaTablesNames {
        val ORDER: List<String> = com.afterow.sanyaoyi.utils.ShenShaTables.ORDER
    }
}
