package com.afterow.sanyaoyi.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong

/** 文件里的一段闭区间 [start, end] */
data class Segment(val index: Int, val start: Long, val end: Long) {
    val length: Long get() = end - start + 1
}

/** 分片切法：只做区间数学，纯函数，好测 */
object SegmentPlan {

    /** 单段目标大小：太小会被连接数拖慢，太大又浪费并发 */
    const val SEGMENT_BYTES = 1_800_000L

    /** 并发上限：再多收益递减，还会把弱网挤死 */
    const val MAX_SEGMENTS = 6

    fun split(total: Long, segmentBytes: Long = SEGMENT_BYTES, maxSegments: Int = MAX_SEGMENTS): List<Segment> {
        if (total <= 0) return emptyList()
        val count = ((total + segmentBytes - 1) / segmentBytes).toInt().coerceIn(1, maxSegments)
        val base = total / count
        val extra = total % count
        var cursor = 0L
        return (0 until count).map { i ->
            val len = base + if (i < extra) 1 else 0
            val segment = Segment(i, cursor, cursor + len - 1)
            cursor += len
            segment
        }
    }
}

/**
 * 分片并发下载：把整包切成几段同时拉，每段独立挑源。
 *
 * - 分段各持一个文件句柄写自己的偏移，互不覆盖；
 * - 某段在某个源上失败，就换下一个源重下这一段，已经下好的段不重来；
 * - 进度按「所有段已写字节之和」算，重试时把该段计数清零，进度不会超过 100%。
 */
class SegmentDownloader(
    private val transport: Transport,
    private val parallelism: Int = 4,
    private val segmentBytes: Long = SegmentPlan.SEGMENT_BYTES
) {

    /**
     * @param ranked 测速排好序的下载地址，越靠前越先试
     * @return 全部段落都完整写入时返回 true
     */
    suspend fun download(
        ranked: List<String>,
        total: Long,
        target: File,
        onProgress: (Int) -> Unit
    ): Boolean {
        val segments = SegmentPlan.split(total, segmentBytes)
        if (segments.isEmpty() || ranked.isEmpty()) return false

        RandomAccessFile(target, "rw").use { it.setLength(total) }

        val counters = segments.map { AtomicLong(0) }
        var lastPercent = -1
        val progressLock = Any()
        val failed = AtomicLong(0)
        val gate = Semaphore(parallelism.coerceAtLeast(1))

        // 进度必须在锁内「读计数 → 算百分比 → 比较」一气做完：
        // 若在锁外先算好百分比再进锁，两个分片线程可能以 42 先、40 后的顺序拿到锁，
        // 进度条就会倒退一格（CI 上偶发的「进度不能倒退」断言失败即由此而来）。
        fun reportProgress() {
            synchronized(progressLock) {
                val sum = counters.sumOf { it.get() }
                val percent = (sum * 100 / total).toInt().coerceIn(0, 100)
                if (percent > lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
        }

        coroutineScope {
            segments.map { segment ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        if (failed.get() > 0) return@withPermit
                        val counter = counters[segment.index]
                        val ok = fetchSegment(ranked, segment, target, counter, ::reportProgress)
                        if (!ok) failed.incrementAndGet()
                    }
                }
            }.awaitAll()
        }

        if (failed.get() > 0) return false
        onProgress(100)
        return target.length() == total
    }

    private fun fetchSegment(
        ranked: List<String>,
        segment: Segment,
        target: File,
        counter: AtomicLong,
        reportProgress: () -> Unit
    ): Boolean {
        for (url in ranked) {
            counter.set(0)
            val ok = runCatching {
                RandomAccessFile(target, "rw").use { out ->
                    out.seek(segment.start)
                    var written = 0L
                    transport.fetch(url, segment.start, segment.end) { buf, n ->
                        out.write(buf, 0, n)
                        written += n
                        counter.set(written)
                        reportProgress()
                    }
                    written
                }
            }.getOrDefault(-1L)
            if (ok == segment.length) return true
        }
        return false
    }
}
