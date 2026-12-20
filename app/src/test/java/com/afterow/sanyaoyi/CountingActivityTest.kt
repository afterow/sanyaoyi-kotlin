package com.afterow.sanyaoyi

import android.widget.Button
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** 报数起卦：验证原始报数 1,1,20 把正确的小成图四数传给排盘页 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class CountingActivityTest {

    private fun startCounting(): CountingActivity =
        Robolectric.buildActivity(CountingActivity::class.java).setup().get()

    @Test
    fun `报数1120传原始报数算的小成图四数1116`() {
        val activity = startCounting()
        activity.findViewById<EditText>(R.id.editText1).setText("1")
        activity.findViewById<EditText>(R.id.editText2).setText("1")
        activity.findViewById<EditText>(R.id.editText3).setText("20")
        activity.findViewById<Button>(R.id.addButton).performClick()
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>().mainLooper).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals("1,1,1,6", started.getStringExtra(DivinationActivity.EXTRA_XIAOCHENG_CODES))
        // 九爻三才卦序仍用归一值（20→4）
        assertEquals("1,1,4", started.getStringExtra(DivinationActivity.EXTRA_JIUYAO_CODES))
        // 三爻：对齐 Python 口径，binary(上→下)=[1,1,0] → 下→上 [0,1,1]
        assertEquals("0,1,1", started.getStringExtra(DivinationActivity.EXTRA_LIST_DATA))
        // 动爻（三数之和口径）：sum=22 → (22-1)%3=0 → 下→上 idx0（初爻）
        assertEquals("0", started.getStringExtra(DivinationActivity.EXTRA_YAOBIAN_LIST))
    }
}
