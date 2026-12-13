package com.afterow.sanyaoyi

import android.content.Context
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat

/**
 * 颜色资源访问入口。
 *
 * 所有原先散落在代码里的硬编码色值已迁到 res/values/colors.xml（色值原样保留）。
 * 本对象持有 Application context，让纯函数/自定义 View/Canvas 绘制处也能按资源取色，
 * 从而把色值集中到单一事实来源，便于换肤与主题化。
 */
object AppColors {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 按颜色资源取 ARGB 值；未初始化时抛错，避免静默返回错误颜色 */
    fun c(@ColorRes resId: Int): Int {
        val ctx = appContext
            ?: error("AppColors 未初始化：请在 Application.onCreate 调用 AppColors.init(this)")
        return ContextCompat.getColor(ctx, resId)
    }
}
