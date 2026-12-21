package com.afterow.sanyaoyi.paipan

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.switchmaterial.SwitchMaterial

/**
 * 排盘配置「细盘」页签的置灰状态局部刷新。
 *
 * 开关只影响置灰，不影响行结构。此前每次拨动都会 renderContent() 重建整块预览
 * （约 300 个视图重新 measure/layout），这里改为直接改已有视图的 alpha 与勾选态。
 *
 * 约定：可置灰的视图打 [previewAlphaTag]，对应开关打 [previewSwitchTag]，
 * 两者都带上「是否细盘 + 配置键」，刷新时按标签回查最新偏好。
 */

private const val TAG_PREFIX = "pv"

/** 置灰目标：整行置灰（alpha 落到 1f / 0.4f，与构建时一致） */
internal fun previewAlphaTag(key: String, major: Boolean): String = "$TAG_PREFIX|a|$major|$key"

/** 对应开关：刷新时同步勾选态（一般为空操作，只是保险） */
internal fun previewSwitchTag(key: String, major: Boolean): String = "$TAG_PREFIX|s|$major|$key"

/**
 * 遍历当前预览区，按标签重算置灰与勾选。
 * 找不到结构的旧视图不会报错——标签缺失时整块回落到完全重建由调用方决定。
 */
internal fun PaipanSheetController.refreshPreviewStates() {
    var touched = false

    fun apply(view: View) {
        @Suppress("UNCHECKED_CAST")
        val tag = view.tag as? String ?: return
        if (!tag.startsWith("$TAG_PREFIX|")) return
        val parts = tag.split('|')
        if (parts.size < 4) return
        val major = parts[2].toBoolean()
        val key = parts[3]
        val on = rowEnabled(context, key, major)
        touched = true
        when (parts[1]) {
            "a" -> {
                view.alpha = if (on) 1f else 0.4f
                // 文本行是逐条置灰的，容器行是整体置灰的，两种都覆盖到
                if (view is ViewGroup) {
                    for (i in 0 until view.childCount) {
                        val child = view.getChildAt(i)
                        if (child is TextView) child.alpha = 1f
                    }
                }
            }
            "s" -> if (view is SwitchMaterial && view.isChecked != on) view.isChecked = on
        }
    }

    fun walk(parent: ViewGroup) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child.tag is String) apply(child)
            if (child is ViewGroup) walk(child)
        }
    }

    walk(contentList)
    // 结构里没有可刷新的标签（例如旧版本留下的视图），退回整块重建保证状态正确
    if (!touched) renderContent()
}
