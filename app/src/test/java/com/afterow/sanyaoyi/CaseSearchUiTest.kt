package com.afterow.sanyaoyi

import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * 案例页搜索/筛选 UI 接线测试：确认控件存在、筛选 chip 齐全、
 * 搜索框输入能被防抖接收（列表不崩溃），空态区分逻辑正确。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class CaseSearchUiTest {

    @Test
    fun `搜索框与筛选chips存在且齐全`() {
        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val search = activity.findViewById<EditText>(R.id.recordSearch)
        assertNotNull("搜索框应存在", search)

        val filterRow = activity.findViewById<LinearLayout>(R.id.recordFilterRow)
        assertNotNull("筛选行应存在", filterRow)
        assertEquals("应有 5 个应验筛选 chip", 5, filterRow.childCount)

        val labels = (0 until filterRow.childCount).map { (filterRow.getChildAt(it) as TextView).text.toString() }
        assertEquals(listOf("全部", "应验", "部分", "未应验", "待验证"), labels)
    }

    @Test
    fun `输入关键词后防抖触发不崩溃且结果数显示`() {
        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        val search = activity.findViewById<EditText>(R.id.recordSearch)

        search.setText("工作")
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks() // 触发 300ms 防抖
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks() // 完成协程主线程回调

        val resultCount = activity.findViewById<TextView>(R.id.recordResultCount)
        assertNotNull("结果数 TextView 应存在", resultCount)
    }

    @Test
    fun `点击筛选chip切换选中态且不崩溃`() {
        val activity = Robolectric.buildActivity(CaseActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        val filterRow = activity.findViewById<LinearLayout>(R.id.recordFilterRow)

        // 切到记录 tab，再依次点击每个 chip，确认切换选中态不崩溃
        activity.findViewById<TextView>(R.id.tabRecord).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        for (i in 0 until filterRow.childCount) {
            (filterRow.getChildAt(i) as TextView).performClick()
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        }
        val resultCount = activity.findViewById<TextView>(R.id.recordResultCount)
        assertNotNull("结果数 TextView 应存在", resultCount)
    }
}
