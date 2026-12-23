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

    /** 启动页在这一屏之后实际启动的页面序列（按启动顺序） */
    private fun launched(shortcut: String?): List<String> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, SplashActivity::class.java)
        if (shortcut != null) intent.putExtra("sanyao_shortcut", shortcut)
        val activity = Robolectric.buildActivity(SplashActivity::class.java, intent).setup().get()
        // 启动图停 500ms，把时钟推过去再取被启动的页面
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900))
        val shadow = shadowOf(activity)
        val names = mutableListOf<String>()
        while (true) {
            val next = shadow.nextStartedActivity ?: break
            names += next.component?.className.orEmpty()
        }
        // Robolectric 的 nextStartedActivity 从队尾弹出，取完要反过来才是真实启动顺序
        names.reverse()
        return names
    }

    @Test
    fun `时间排盘落到时间排盘页且首页垫在下面`() {
        assertEquals(
            listOf(HomeActivity::class.java.name, TimeScheduleActivity::class.java.name),
            launched("time")
        )
    }

    @Test
    fun `时空八字落到八字页且首页垫在下面`() {
        assertEquals(
            listOf(HomeActivity::class.java.name, BaziActivity::class.java.name),
            launched("bazi")
        )
    }

    @Test
    fun `没有标记时只进主页`() {
        assertEquals(listOf(HomeActivity::class.java.name), launched(null))
    }

    @Test
    fun `认不出的标记退回主页`() {
        assertEquals(listOf(HomeActivity::class.java.name), launched("unknown"))
    }
}
