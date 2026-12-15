package com.afterow.sanyaoyi

import android.os.Looper
import java.time.Duration.ofMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 流式节流器：拼接完整、按节拍刷新、结束落地全文、结束后不再刷新 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamThrottleTest {

    @Test
    fun `多次 append 拼接完整 且 finish 落地最终全文`() {
        val rendered = mutableListOf<String>()
        val throttle = StreamThrottle { rendered.add(it) }

        // IO 线程式连续追加；未到节拍前不应刷新
        throttle.append("卦象")
        throttle.append("总论")
        throttle.append("大势平稳")
        assertEquals("卦象总论大势平稳", throttle.text())
        assertTrue("未到 90ms 节拍前不刷新", rendered.isEmpty())

        // 推进主线程 looper 到节拍，触发一次刷新
        shadowOf(Looper.getMainLooper()).idleFor(ofMillis(100))
        assertTrue("节拍后应刷新一次", rendered.isNotEmpty())
        assertEquals("卦象总论大势平稳", rendered.last())

        // finish 落地全文
        val full = throttle.finish()
        assertEquals("卦象总论大势平稳", full)
        assertEquals("卦象总论大势平稳", rendered.last())
    }

    @Test
    fun `finish 后 append 不再生效 且不会重复刷新`() {
        val rendered = mutableListOf<String>()
        val throttle = StreamThrottle { rendered.add(it) }

        throttle.append("正文")
        val countAfterAppend = rendered.size
        throttle.finish()
        val countAfterFinish = rendered.size
        assertTrue("finish 应触发落地", countAfterFinish > countAfterAppend)

        throttle.append("多余内容")
        shadowOf(Looper.getMainLooper()).idleFor(ofMillis(200))
        assertEquals("结束后追加应被忽略", "正文", throttle.text())
        assertEquals("结束后不应再刷新", countAfterFinish, rendered.size)
    }
}
