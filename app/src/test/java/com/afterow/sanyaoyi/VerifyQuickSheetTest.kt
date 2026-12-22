package com.afterow.sanyaoyi

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * 卦例长按面板：四态齐全、选中即回调、删除入口仍在、列表长按能拉起面板。
 *
 * 重点验证「不再走编辑浮窗也能改应验」——这是这一轮交互改动的价值所在。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class VerifyQuickSheetTest {

    private val opened = mutableListOf<CaseActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun sampleRecord(verification: String = Verification.PENDING): DivinationRecord =
        DivinationRecord(
            createdAt = 1765500000000L,
            source = RecordSource.TIME,
            dateTime = "2026-12-16T12:27",
            lines = "[1,0,0]", changingLines = "[1]", chart = "[]",
            manGua = "震", bianGua = "兑",
            question = "长按面板用例",
            verification = verification
        )

    /** 四态行都在，当前状态打勾，点某一态走 onPick 且面板关闭 */
    @After
    fun closePages() {
        opened.forEach { runCatching { it.finish() } }
        opened.clear()
    }

    @Test
    fun `四态齐全且选中即回调`() {
        val picked = mutableListOf<String>()
        val sheet = VerifyQuickSheet.create(
            context, sampleRecord(), onPick = { picked.add(it) }, onDelete = {}
        )
        sheet.show()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(
            "应摊开四态（含撤销用的待验证）",
            listOf(Verification.YES, Verification.PART, Verification.NO, Verification.PENDING),
            sheet.rows.keys.toList()
        )

        sheet.rows[Verification.PART]!!.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(listOf(Verification.PART), picked)
    }

    /** 长按不再直接问删，但删除入口仍在面板底部 */
    @Test
    fun `删除入口保留`() {
        var deleted = false
        val sheet = VerifyQuickSheet.create(
            context, sampleRecord(), onPick = {}, onDelete = { deleted = true }
        )
        sheet.show()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val dialogView = sheet.dialog!!.window!!.decorView
        val delete = findText(dialogView, "删除卦例")
        assertNotNull("面板底部应保留删除入口", delete)
        delete!!.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue(deleted)
    }

    /** 列表长按 → 面板 → 选应验 → 库里立即变成 yes */
    @Test
    fun `长按列表选中应验后写库`() {
        val dao = AppDatabase.get(context).recordDao()
        AppDatabase.ioExecutor.submit { dao.insert(sampleRecord()) }.get()

        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        opened += activity
        activity.findViewById<View>(R.id.tabRecord).performClick()
        val list = activity.findViewById<RecyclerView>(R.id.recordList)
        // 卦例在 IO 线程读库后才 submit 到 adapter，这里等它落地
        repeat(40) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            if (list.adapter?.itemCount ?: 0 > 0) return@repeat
            Thread.sleep(50)
        }
        assertTrue("列表应加载出卦例", (list.adapter?.itemCount ?: 0) >= 1)
        // 同库可能留有前面用例的数据，按问事文案定位到本条
        val row = (0 until list.childCount)
            .map { list.getChildAt(it) }
            .firstOrNull { child -> findText(child, "长按面板用例") != null }
        assertNotNull("应能定位到本条卦例的行", row)
        row!!.performLongClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val sheet = activity.verifySheet
        assertNotNull("长按应弹出应验面板", sheet)
        val yesRow = sheet!!.rows[Verification.YES]
        assertNotNull("面板应有「应验」一行", yesRow)
        yesRow!!.performClick()
        // 写库在 lifecycleScope + IO 线程上，等它落地再断言
        var stored: DivinationRecord? = null
        repeat(40) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            stored = AppDatabase.ioExecutor.submit<DivinationRecord?> {
                dao.search("长按面板用例", null, 10, 0).firstOrNull()
            }.get()
            if (stored?.verification == Verification.YES) return@repeat
            Thread.sleep(50)
        }
        assertEquals("应验状态应已写库", Verification.YES, stored?.verification)
    }

    /** 刷新回归：重进页面（onResume 再取一次）不该把已显示的卦例清空 */
    @Test
    fun `刷新后列表仍保留卦例`() {
        val dao = AppDatabase.get(context).recordDao()
        AppDatabase.ioExecutor.submit { dao.insert(sampleRecord()) }.get()

        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        opened += activity
        activity.findViewById<View>(R.id.tabRecord).performClick()
        val list = activity.findViewById<RecyclerView>(R.id.recordList)
        repeat(40) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            if (list.adapter?.itemCount ?: 0 > 0) return@repeat
            Thread.sleep(50)
        }
        val first = list.adapter!!.itemCount
        assertTrue("首次应加载出卦例", first >= 1)

        // 模拟再刷新一次（onResume / 保存后回刷）
        activity.findViewById<View>(R.id.tabRecord).performClick()
        repeat(20) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            Thread.sleep(30)
        }
        assertEquals("刷新后条数不应变化", first, list.adapter!!.itemCount)
    }

    private fun findText(root: View, text: String): View? {
        if (root is android.widget.TextView && root.text.toString() == text) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                findText(root.getChildAt(i), text)?.let { return it }
            }
        }
        return null
    }
}
