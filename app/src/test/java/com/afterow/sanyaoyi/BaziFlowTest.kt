package com.afterow.sanyaoyi

import android.content.Context
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** 默认只选到流年：流日先隐藏，选流月后才出现；点「今」回到今天 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class BaziFlowTest {

    private fun launch(): BaziActivity {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(2026, 12, 12, 12, 27), "男"
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        // 运程卡片现仅在「专业细盘」展示，切到该 tab 后再验证流日/流月交互
        activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
            .getTabAt(2)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        val decor = activity.window.decorView
        decor.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1233, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(2742, android.view.View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1233, 2742)
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    @Test
    fun `默认隐藏流日 选流月后显示`() {
        val activity = launch()
        val dayRow = activity.findViewById<View>(R.id.dayRow)
        assertEquals("默认应隐藏流日", View.GONE, dayRow.visibility)

        val monthList = activity.findViewById<RecyclerView>(R.id.monthList)
        assertNotNull(monthList.getChildAt(0))
        monthList.getChildAt(0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("选流月后应显示流日", View.VISIBLE, dayRow.visibility)
    }

    @Test
    fun `今按钮定位到今天`() {
        val activity = launch()
        activity.findViewById<View>(R.id.todayButton).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("点今后应显示流日", View.VISIBLE, activity.findViewById<View>(R.id.dayRow).visibility)
    }
}
