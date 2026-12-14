package com.afterow.sanyaoyi

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** 问真版式：小运（起运前逐年）并入大运行，作为大运行前几格，不再单独占一行 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class MinorMergedIntoDecadeTest {

    @Before
    fun syncCompute() {
        BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate
    }

    @After
    fun resetCompute() {
        BaziViewModel.testComputeDispatcher = null
    }

    @Test
    fun `大运行首格是合并的小运 且不再逐年展开`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(1990, 1, 1, 0, 0), "男"
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
            .getTabAt(2)?.select()
        shadowOf(Looper.getMainLooper()).idle()

        val vm = ViewModelProvider(activity)[BaziViewModel::class.java]
        val decadeList = activity.findViewById<RecyclerView>(R.id.decadeList)

        // 起运前小运合并成 1 格 + 十步大运；不再按每年一格展开
        val expected = (if (vm.minors.isEmpty()) 0 else 1) + vm.decades.size
        assertEquals(
            "大运行应为 1 个合并小运格 + 大运，minorYears=${vm.minors.size} decade=${vm.decades.size}",
            expected,
            decadeList.adapter?.itemCount
        )

        // 若存在起运前小运，第一格顶部应为「小运 / 1~N岁」，干支与小运首柱一致
        if (vm.minors.isNotEmpty()) {
            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2742, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1233, 2742)
            shadowOf(Looper.getMainLooper()).idle()
            val first = decadeList.getChildAt(0)
            val top = first?.findViewById<TextView>(R.id.cardTop)?.text?.toString().orEmpty()
            assertTrue("大运行首格应是合并小运，实际=$top", top.contains("小运") && top.contains("岁"))
            val stem = first?.findViewById<TextView>(R.id.cardStem)?.text?.toString().orEmpty()
            assertTrue("首格干支应为小运首柱 ${vm.minors.first().name}，实际=$stem",
                stem.contains(vm.minors.first().name.take(1)))
        }
    }
}
