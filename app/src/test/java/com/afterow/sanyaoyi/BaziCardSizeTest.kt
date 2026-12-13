package com.afterow.sanyaoyi

import android.content.Context
import android.os.Looper
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** 大运/小运/流年/流月/流日 五排卡片必须等宽 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class BaziCardSizeTest {

    @Test
    fun `五排卡片等宽`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(2026, 12, 12, 12, 27), "男"
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        // 运程卡片现仅在「专业细盘」展示，切到该 tab 后再验证五排等宽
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
        val ids = listOf(
            R.id.decadeList, R.id.minorList, R.id.yearList, R.id.monthList, R.id.dayList
        )
        val sizes = ids.mapNotNull { id ->
            val list = activity.findViewById<RecyclerView>(id)
            list.getChildAt(0)?.let { it.width to it.height }
        }
        val widths = sizes.map { it.first }.distinct()
        assertEquals("五排卡片应等宽：$sizes", 1, widths.size)
    }
}
