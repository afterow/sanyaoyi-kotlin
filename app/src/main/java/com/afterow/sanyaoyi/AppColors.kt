package com.afterow.sanyaoyi

import android.content.Context
import android.content.res.Configuration
import android.util.SparseIntArray
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat

/**
 * 颜色资源访问入口。
 *
 * 所有原先散落在代码里的硬编码色值已迁到 res/values/colors.xml（色值原样保留）。
 * 本对象持有 Application context，让纯函数/自定义 View/Canvas 绘制处也能按资源取色，
 * 从而把色值集中到单一事实来源，便于换肤与主题化。
 *
 * 性能：自定义 View 的 onDraw 每帧会多次调用 c()，若每次都走 ContextCompat.getColor
 * 的资源解析会产生可观的查找开销。这里按 uiMode（日/夜）缓存已解析的 ARGB 值：
 * 同一主题下直接命中内存缓存，切换日/夜模式时自动失效重建。取色来源与缓存 key 都
 * 来自 applicationContext 的 configuration，因此换肤行为与不缓存时完全一致。
 */
object AppColors {
    @Volatile
    private var appContext: Context? = null

    /** 当前缓存对应的 uiMode（日/夜掩码），变化时整体失效 */
    private var cachedUiMode = -1

    /** resId -> 已解析的 ARGB 值 */
    private val colorCache = SparseIntArray()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 按颜色资源取 ARGB 值；未初始化时抛错，避免静默返回错误颜色 */
    fun c(@ColorRes resId: Int): Int {
        val ctx = appContext
            ?: error("AppColors 未初始化：请在 Application.onCreate 调用 AppColors.init(this)")
        val uiMode = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return synchronized(this) {
            if (cachedUiMode != uiMode) {
                colorCache.clear()
                cachedUiMode = uiMode
            }
            val idx = colorCache.indexOfKey(resId)
            if (idx >= 0) {
                colorCache.valueAt(idx)
            } else {
                val color = ContextCompat.getColor(ctx, resId)
                colorCache.put(resId, color)
                color
            }
        }
    }
}
