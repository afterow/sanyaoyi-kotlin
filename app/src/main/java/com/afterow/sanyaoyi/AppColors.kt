package com.afterow.sanyaoyi

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.util.SparseIntArray
import android.view.ContextThemeWrapper
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat

/**
 * 颜色资源访问入口。
 *
 * 颜色资源统一通过 ?attr/ 间接引用主题属性，因此这里必须持有「带主题」的 Context；
 * 缓存键同时包含主题 id 与 uiMode，避免切换主题后命中旧色值。
 */
object AppColors {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var themedContext: Context? = null

    /** 当前缓存对应的「主题 id 哈希 + uiMode」整数键，变化时整体失效（避免每次拼字符串） */
    private var cachedKey = Int.MIN_VALUE

    /** resId -> 已解析的 ARGB 值 */
    private val colorCache = SparseIntArray()

    fun init(context: Context) {
        appContext = context.applicationContext
        onThemeChanged(context)
    }

    /** 主题切换或 Activity 创建时刷新带主题的 Context 并清空缓存 */
    fun onThemeChanged(context: Context) {
        val base = context.applicationContext
        themedContext = if (context is Activity) {
            ContextThemeWrapper(base, context.theme)
        } else {
            ContextThemeWrapper(base, ThemeManager.styleRes(context))
        }
        synchronized(this) {
            colorCache.clear()
            cachedKey = Int.MIN_VALUE
        }
    }

    /** 按颜色资源取 ARGB 值；未初始化时抛错，避免静默返回错误颜色 */
    fun c(@ColorRes resId: Int): Int {
        val ctx = themedContext ?: appContext
            ?: error("AppColors 未初始化：请在 Application.onCreate 调用 AppColors.init(this)")
        val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        // 整数键：主题 id 哈希 + 夜间位，避免每次取色都拼一个字符串
        val key = (ThemeManager.current(ctx).id.hashCode() shl 1) or (if (night) 1 else 0)
        return synchronized(this) {
            if (cachedKey != key) {
                colorCache.clear()
                cachedKey = key
            }
            val idx = colorCache.indexOfKey(resId)
            if (idx >= 0) {
                colorCache.valueAt(idx)
            } else {
                val color = ThemeColorMap.ATTRS[resId]?.let { attr ->
                    ThemeManager.colorOf(ctx, ThemeManager.current(ctx), attr)
                } ?: ContextCompat.getColor(ctx, resId)
                colorCache.put(resId, color)
                color
            }
        }
    }
}
