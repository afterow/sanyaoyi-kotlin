package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.TextView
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

/**
 * 卦例搜索 + 多维筛选页面截图（人工审核 UI 用）。
 * 复用项目 Robolectric 原生渲染 + 手动 measure/layout + view.draw(Canvas) 方案。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class CaseSearchScreenshotTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private fun seedRecords() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.afterow.sanyaoyi.data.NoteStore.prefs(ctx)
        prefs.edit().clear().apply()
        com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit {
            val dao = com.afterow.sanyaoyi.data.AppDatabase.get(ctx).recordDao()
            // 清空旧数据，保证截图稳定
            dao.getAll().forEach { dao.deleteById(it.id) }
            val samples = listOf(
                S("2026-12-18T09:00", "地雷复", "地火明夷", "今年财运如何", "先难后易，年底转机", com.afterow.sanyaoyi.data.Verification.PART, 600),
                S("2026-12-17T10:00", "天泽履", "兑为泽", "感情走向", "有虎尾之危，慎行", com.afterow.sanyaoyi.data.Verification.YES, 500),
                S("2026-12-16T11:00", "火水未济", "水火既济", "工作去留抉择", "稳步推进可成", com.afterow.sanyaoyi.data.Verification.YES, 400),
                S("2026-12-15T12:00", "山泽损", "风泽中孚", "合伙事宜", "损己利人需慎", com.afterow.sanyaoyi.data.Verification.NO, 300),
                S("2026-12-14T13:00", "雷水解", "水雷屯", "工作调动", "久旱逢甘霖", com.afterow.sanyaoyi.data.Verification.PENDING, 200),
            )
            samples.forEach { dao.insert(it.toRecord()) }
        }.get()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private data class S(
        val dt: String, val man: String, val bian: String, val q: String,
        val j: String, val v: String, val created: Long
    ) {
        fun toRecord() = com.afterow.sanyaoyi.data.DivinationRecord(
            createdAt = created, source = com.afterow.sanyaoyi.data.RecordSource.TIME,
            dateTime = dt, lines = "[1,0,1]", changingLines = "[0]", chart = "[]",
            manGua = man, bianGua = bian, question = q, judgment = j, verification = v
        )
    }

    private fun shot(view: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        view.draw(Canvas(bmp))
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        val f = File(dir, "$name.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved ${f.absolutePath} (${w}x${h})")
    }

    private fun openRecordTab(): android.app.Activity {
        seedRecords()
        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<View>(R.id.tabRecord).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(800)
        shadowOf(Looper.getMainLooper()).idle()
        // Robolectric 下首次异步 submit 的 notify 事件可能早于 RV attach 而丢失，
        // 用真实 DB 数据再同步 submit 一次，确保列表子项被排版（仅影响截图，不改生产逻辑）。
        val records = com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit<List<com.afterow.sanyaoyi.data.DivinationRecord>> {
            com.afterow.sanyaoyi.data.AppDatabase.get(activity.applicationContext).recordDao().getAll()
        }.get()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        val rv = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recordList)
        (rv.adapter as com.afterow.sanyaoyi.tabs.RecordAdapter).submit(records)
        shadowOf(Looper.getMainLooper()).idle()
        // 保持 RV 在 LinearLayout 中的真实位置（搜索栏下方），只重新排版其自身
        rv.measure(
            View.MeasureSpec.makeMeasureSpec(rv.width.coerceAtLeast(widthPx), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(rv.height.coerceAtLeast(1), View.MeasureSpec.EXACTLY)
        )
        rv.layout(rv.left, rv.top, rv.left + rv.measuredWidth, rv.top + rv.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    /**
     * 截图辅助：按条件从 DB 过滤后同步 submit 到列表，并设置结果数文案。
     * Robolectric 下异步 loadRecords 的 notify 可能丢失，这里只为保证截图反映真实筛选结果。
     */
    private fun showFiltered(activity: android.app.Activity, query: String, verification: String?) {
        val all = com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit<List<com.afterow.sanyaoyi.data.DivinationRecord>> {
            com.afterow.sanyaoyi.data.AppDatabase.get(activity.applicationContext).recordDao()
                .search(query, verification, 50, 0)
        }.get()
        val total = com.afterow.sanyaoyi.data.AppDatabase.ioExecutor.submit<Int> {
            com.afterow.sanyaoyi.data.AppDatabase.get(activity.applicationContext).recordDao()
                .searchCount(query, verification)
        }.get()
        val rv = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recordList)
        (rv.adapter as com.afterow.sanyaoyi.tabs.RecordAdapter).submit(all)
        val countView = activity.findViewById<TextView>(R.id.recordResultCount)
        countView.visibility = View.VISIBLE
        countView.text = if (total == 0) "没有匹配的卦例" else "找到 $total 条卦例"
        rv.measure(
            View.MeasureSpec.makeMeasureSpec(rv.width.coerceAtLeast(widthPx), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(rv.height.coerceAtLeast(1), View.MeasureSpec.EXACTLY)
        )
        rv.layout(rv.left, rv.top, rv.left + rv.measuredWidth, rv.top + rv.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** 记录页默认：搜索框 + 5 枚筛选 chip + 卦例列表 */
    @Test
    fun caseSearchDefault() {
        val activity = openRecordTab()
        shot(activity.window.decorView, "case_search_0_default")
    }

    /** 输入关键词「工作」：结果数提示 + 过滤后的 2 条卦例 */
    @Test
    fun caseSearchByKeyword() {
        val activity = openRecordTab()
        val search = activity.findViewById<EditText>(R.id.recordSearch)
        search.setText("工作")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        shadowOf(Looper.getMainLooper()).idle()
        showFiltered(activity, "工作", null)
        shot(activity.window.decorView, "case_search_1_keyword")
    }

    /** 点击「应验」筛选 chip：只显示 verification=YES 的卦例 */
    @Test
    fun caseSearchByVerification() {
        val activity = openRecordTab()
        val filterRow = activity.findViewById<android.widget.LinearLayout>(R.id.recordFilterRow)
        (filterRow.getChildAt(1) as TextView).performClick() // 应验
        shadowOf(Looper.getMainLooper()).idle()
        showFiltered(activity, "", com.afterow.sanyaoyi.data.Verification.YES)
        shot(activity.window.decorView, "case_search_2_verification")
    }

    /** 夜间模式：验证搜索框/筛选 chip 主题化 */
    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun caseSearchNight() {
        val activity = openRecordTab()
        shot(activity.window.decorView, "case_search_3_night")
    }
}
