package com.afterow.sanyaoyi

import android.widget.LinearLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeSettingsActivityTest {

    @After
    fun tearDown() {
        ThemeManager.set(
            ApplicationProvider.getApplicationContext<android.app.Application>(),
            AppTheme.CLASSIC
        )
    }

    @Test
    fun `主题配置页展示六张主题卡且点击可切换`() {
        val activity = Robolectric.buildActivity(ThemeSettingsActivity::class.java)
            .setup().get()
        val list = activity.findViewById<LinearLayout>(R.id.themeList)
        assertEquals("配置页应展示六套主题", 6, list.childCount)

        list.getChildAt(4).performClick() // 星河
        assertEquals(AppTheme.COSMOS, ThemeManager.current(activity))
    }
}
