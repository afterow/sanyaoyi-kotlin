package com.afterow.sanyaoyi

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.TextView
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

/** 验证本轮三处新增：基本信息星宿/空亡/胎息、基本盘原局关系三行、基本盘隐藏起运司令 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class BaziNewUiTest {

    @Before fun sync() { BaziViewModel.testComputeDispatcher = Dispatchers.Main.immediate }
    @After fun reset() { BaziViewModel.testComputeDispatcher = null }

    private fun launch(): BaziActivity {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val intent = BaziActivity.createIntent(ctx, LocalDateTime.of(1990, 1, 1, 0, 0), "男")
        val a = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        return a
    }

    private fun dumpText(v: View): String = buildString {
        if (v is TextView) append(v.text).append('\n')
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) append(dumpText(v.getChildAt(i)))
    }

    @Test
    fun `基本信息含星宿空亡胎息`() {
        val a = launch()
        a.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs).getTabAt(0)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        val txt = dumpText(a.findViewById(R.id.basicInfoPanel))
        assertTrue("缺星宿: $txt", txt.contains("星宿"))
        assertTrue("缺空亡: $txt", txt.contains("空亡"))
        assertTrue("缺胎息: $txt", txt.contains("胎息"))
        assertTrue("星宿应为心宿: $txt", txt.contains("心宿"))
    }

    @Test
    fun `基本命盘含原局三行且隐藏起运司令`() {
        val a = launch()
        a.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs).getTabAt(1)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        val txt = dumpText(a.findViewById(R.id.baziTable))
        assertTrue("缺原局天干: $txt", txt.contains("原局天干"))
        assertTrue("缺原局地支: $txt", txt.contains("原局地支"))
        assertTrue("缺原局整柱: $txt", txt.contains("原局整柱"))
        assertEquals("基本盘应隐藏起运司令栏",
            View.GONE, a.findViewById<View>(R.id.fortuneMetaBar).visibility)
    }
}
