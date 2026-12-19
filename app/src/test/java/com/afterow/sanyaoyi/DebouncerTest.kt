package com.afterow.sanyaoyi

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 输入防抖回归：连续输入只触发最后一次，取消后不再触发 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DebouncerTest {

    @Test
    fun `连续输入只触发最后一次`() {
        val fired = mutableListOf<String>()
        val debouncer = Debouncer(delayMs = 300) { fired.add(it) }

        debouncer.submit("气")
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        debouncer.submit("事业")
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        debouncer.submit("事业财")
        assertEquals("静默期内不应触发", 0, fired.size)

        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        assertEquals("只应触发最后一次输入", listOf("事业财"), fired)
    }

    @Test
    fun `取消后不再触发`() {
        val fired = mutableListOf<String>()
        val debouncer = Debouncer(delayMs = 300) { fired.add(it) }

        debouncer.submit("卦")
        debouncer.cancel()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        assertEquals("取消后不应触发", 0, fired.size)
    }

    @Test
    fun `静默期满后正常触发`() {
        val fired = mutableListOf<String>()
        val debouncer = Debouncer(delayMs = 200) { fired.add(it) }

        debouncer.submit("test")
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200))
        assertEquals(listOf("test"), fired)
    }
}
