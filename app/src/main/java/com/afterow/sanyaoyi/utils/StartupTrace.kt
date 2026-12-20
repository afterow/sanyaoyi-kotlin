package com.afterow.sanyaoyi.utils

import android.os.Trace

/**
 * 冷启动分段打点。
 *
 * 段名在 Perfetto / `adb shell atrace -t 5 gfx view` 里直接可见，
 * 也可配合 `adb shell am start -W` 看总耗时；只在启动路径上用，不要放进绘制循环。
 */
object StartupTrace {

    /** 包一段同步代码，异常也会正确闭合 */
    inline fun <T> section(name: String, block: () -> T): T {
        Trace.beginSection(name)
        try {
            return block()
        } finally {
            Trace.endSection()
        }
    }

    fun begin(name: String) = Trace.beginSection(name)

    fun end() = Trace.endSection()
}
