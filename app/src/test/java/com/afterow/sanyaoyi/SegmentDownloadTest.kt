package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.update.Probe
import com.afterow.sanyaoyi.update.Segment
import com.afterow.sanyaoyi.update.SegmentDownloader
import com.afterow.sanyaoyi.update.SegmentPlan
import com.afterow.sanyaoyi.update.SourceProbe
import com.afterow.sanyaoyi.update.Transport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * 分片下载与测速排序的离线验证：用假 Transport 代替网络，
 * 钉住「分片覆盖完整」「慢源排后面」「某段在某源失败要换源续下」这几件事。
 */
class SegmentDownloadTest {

    /** 假通道：按 Range 从内存字节里切，可指定哪些地址会失败 */
    private class FakeTransport(
        private val data: ByteArray,
        private val failing: Set<String> = emptySet(),
        private val delayMs: Long = 0
    ) : Transport {

        val calls = AtomicInteger()

        override fun fetch(url: String, start: Long, end: Long, sink: (ByteArray, Int) -> Unit) {
            calls.incrementAndGet()
            if (delayMs > 0) Thread.sleep(delayMs)
            if (url in failing) error("模拟该源不可用")
            require(end < data.size) { "越界" }
            var pos = start.toInt()
            val last = end.toInt()
            while (pos <= last) {
                val n = minOf(4096, last - pos + 1)
                sink(data.copyOfRange(pos, pos + n), n)
                pos += n
            }
        }

        override fun totalSize(url: String): Long = data.size.toLong()
    }

    private fun tempFile(): File = File.createTempFile("seg", ".bin").apply { deleteOnExit() }

    @Test
    fun `分片首尾相接且覆盖整包`() {
        val total = 10_000_001L
        val segments = SegmentPlan.split(total)
        assertTrue(segments.size in 2..SegmentPlan.MAX_SEGMENTS)
        assertEquals(0L, segments.first().start)
        assertEquals(total - 1, segments.last().end)
        segments.zipWithNext().forEach { (a, b) ->
            assertEquals("第 ${a.index} 段与下一段之间不能有空洞", a.end + 1, b.start)
        }
        assertEquals(total, segments.sumOf { it.length })
    }

    @Test
    fun `小文件不切片`() {
        val segments = SegmentPlan.split(700_000)
        assertEquals(listOf(Segment(0, 0, 699_999)), segments)
    }

    @Test
    fun `总长为零不切片`() {
        assertTrue(SegmentPlan.split(0).isEmpty())
    }

    @Test
    fun `测速排序把慢的和挂掉的放到后面`() {
        val ranked = SourceProbe.rank(
            listOf(
                Probe("slow", millis = 4000, bytes = 512_000, failed = false),
                Probe("dead", millis = 20, bytes = 0, failed = true),
                Probe("fast", millis = 500, bytes = 512_000, failed = false)
            )
        )
        assertEquals(listOf("fast", "slow", "dead"), ranked)
    }

    @Test
    fun `分片并发下载拼出的文件与原文件一致且进度到 100`() = runBlocking {
        val data = ByteArray(2_500_000) { (it % 251).toByte() }
        val target = tempFile()
        val transport = FakeTransport(data)
        val percents = mutableListOf<Int>()

        val ok = SegmentDownloader(transport, parallelism = 3).download(
            ranked = listOf("https://a", "https://b"),
            total = data.size.toLong(),
            target = target,
            onProgress = { percents += it }
        )

        assertTrue("分片下载应成功", ok)
        assertArrayEquals(data, target.readBytes())
        assertEquals(100, percents.last())
        assertTrue("进度不能倒退", percents.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `某段在首选源失败会换源续下`() = runBlocking {
        val data = ByteArray(2_000_000) { (it % 97).toByte() }
        val target = tempFile()
        val transport = FakeTransport(data, failing = setOf("https://bad"))

        val ok = SegmentDownloader(transport, parallelism = 2).download(
            ranked = listOf("https://bad", "https://good"),
            total = data.size.toLong(),
            target = target,
            onProgress = {}
        )

        assertTrue("换源之后应能下完", ok)
        assertArrayEquals(data, target.readBytes())
        assertTrue("应当尝试过坏源", transport.calls.get() > 1)
    }

    @Test
    fun `所有源都失败时不报成功`() = runBlocking {
        val data = ByteArray(1_000_000)
        val target = tempFile()
        val transport = FakeTransport(data, failing = setOf("https://bad"))

        val ok = SegmentDownloader(transport, parallelism = 2).download(
            ranked = listOf("https://bad"),
            total = data.size.toLong(),
            target = target,
            onProgress = {}
        )

        assertTrue("没有可用源时不能认为下载完成", !ok)
    }
}
