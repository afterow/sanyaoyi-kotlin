package com.afterow.sanyaoyi

import android.os.Handler
import android.os.Looper

/**
 * 输入防抖器：连续触发时只在最后一次输入静默 [delayMs] 后执行回调。
 *
 * 用途：卦例搜索框等——用户每敲一个字符就触发查询会卡顿，
 * 防抖后只在停顿后查一次，减少无意义查询。
 *
 * 线程约定：[submit] 与 [cancel] 均在主线程调用。
 */
class Debouncer(
    private val delayMs: Long = DEFAULT_DELAY_MS,
    private val action: (String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: String? = null

    private val runnable = Runnable {
        val value = pending
        pending = null
        if (value != null) action(value)
    }

    /** 提交一次输入；重复提交会重置计时，只有最后一次会触发 */
    fun submit(value: String) {
        pending = value
        handler.removeCallbacks(runnable)
        handler.postDelayed(runnable, delayMs)
    }

    /** 取消尚未触发的输入（如页面销毁、清空搜索框） */
    fun cancel() {
        pending = null
        handler.removeCallbacks(runnable)
    }

    companion object {
        const val DEFAULT_DELAY_MS = 300L
    }
}
