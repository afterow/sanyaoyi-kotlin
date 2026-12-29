package com.afterow.sanyaoyi

import android.os.Looper
import android.widget.TextView
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 「我的」页历史入口副标题：首帧必须先给出日期，条数由后台解析后补上。
 *
 * 这条守的是审计里的 P1——updateHistorySummary 曾经在 UI 线程读 424KB JSON，
 * 现在的约定是「同步只设文案，读取与解析必须在 Dispatchers.IO」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi", application = SanyaoApp::class)
class RecordsTabSummaryTest {

    @Test
    fun `历史副标题首帧给出日期且最终补上条数或空态`() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_profile
        shadowOf(Looper.getMainLooper()).idle()

        val summary = activity.findViewById<TextView>(R.id.historySummary)
        assertTrue("找不到历史入口副标题", summary != null)
        // 首帧：日期已经摆上（不等 JSON 解析）
        assertTrue("首帧应含日期：${summary.text}", summary.text.contains("月") && summary.text.contains("日"))

        // 等后台解析回来补条数（12 月 28 日有数据，文案会变成「… · 收录 N 条 · …」）
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (summary.text.contains("收录")) break
            Thread.sleep(50)
        }
        assertTrue("最终文案应补上收录条数：${summary.text}", summary.text.contains("收录"))
    }
}
