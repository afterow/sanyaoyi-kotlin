package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * 长按图标快捷方式的路由：启动页收到标记后要落到对的目标页，
 * 认不出的标记必须退回主页，不能停在启动图上。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class ShortcutRoutingTest {

    private fun targetOf(shortcut: String?): String? {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, SplashActivity::class.java)
        if (shortcut != null) intent.putExtra("sanyao_shortcut", shortcut)
        val activity = Robolectric.buildActivity(SplashActivity::class.java, intent).setup().get()
        // 启动图停 500ms，把时钟推过去再取下一个被启动的页面
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900))
        return shadowOf(activity).nextStartedActivity?.component?.className
    }

    @Test
    fun `时间起卦落到时间起卦页`() {
        assertEquals(TimeScheduleActivity::class.java.name, targetOf("time"))
    }

    @Test
    fun `八字排盘落到八字页`() {
        assertEquals(BaziActivity::class.java.name, targetOf("bazi"))
    }

    @Test
    fun `没有标记时照旧进主页`() {
        assertEquals(HomeActivity::class.java.name, targetOf(null))
    }

    @Test
    fun `认不出的标记退回主页`() {
        assertEquals(HomeActivity::class.java.name, targetOf("unknown"))
    }
}
