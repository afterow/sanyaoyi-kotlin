package com.afterow.sanyaoyi

import android.os.Handler
import android.os.Looper

/**
 * 流式输出 UI 节流器。
 *
 * 背景：LLM 每吐一个 token 就回调一次，若在回调里直接 setText(全文)，
 * 长文本下会造成 O(n^2) 的字符串扫描 + 主线程高频 measure/layout/draw，
 * 表现为「越到后面越卡」。
 *
 * 做法（对齐业界主流实践：后台只拼接、主线程按节拍刷新）：
 * - 生产者（IO 线程）只做 StringBuilder.append，O(1)；
 * - 消费者（主线程）按固定节拍（默认 90ms ≈ 11fps）刷新一次，把刷新频率
 *   从「每 token 一次」降到「每 90ms 一次」，布局次数降一个数量级；
 * - 结束时调用 [finish] 取消待执行的刷新，立即落地最终全文。
 *
 * 线程约定：[append] 可在任意线程调用；[render] 与 [finish] 在主线程执行。
 */
class StreamThrottle(
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val render: (String) -> Unit,
) {
    private val buffer = StringBuilder()
    private val handler = Handler(Looper.getMainLooper())
    private var scheduled = false
    private var finished = false

    private val flushRunnable = Runnable {
        val snapshot: String
        synchronized(this) {
            scheduled = false
            snapshot = buffer.toString()
        }
        if (snapshot.isNotEmpty()) render(snapshot)
    }

    /** 生产者调用（IO 线程）：追加一块文本 */
    @Synchronized
    fun append(chunk: String) {
        if (chunk.isEmpty() || finished) return
        buffer.append(chunk)
        if (!scheduled) {
            scheduled = true
            handler.postDelayed(flushRunnable, intervalMs)
        }
    }

    /** 当前累计全文 */
    @Synchronized
    fun text(): String = buffer.toString()

    /** 主线程调用：取消待执行刷新，立即落地最终全文 */
    fun finish(): String {
        val full: String
        synchronized(this) {
            finished = true
            handler.removeCallbacks(flushRunnable)
            full = buffer.toString()
        }
        render(full)
        return full
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 90L
    }
}
