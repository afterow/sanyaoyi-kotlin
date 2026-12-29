package com.afterow.sanyaoyi.ui

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

/**
 * 卡片式页面（历史上的今天、应验看板）共用的排版基件。
 *
 * 尺寸与颜色只在这里定义一次：卡片内边距 16/14dp、卡片间距 10dp、标题 15sp 粗体、
 * 正文 12sp 三级文字、分隔线 1dp。页面里保留同名薄包装，调用点无需改动。
 */
object CardBlocks {

    fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    /** 白底卡片；[title] 非空时先加一行粗体标题，再交给 [build] 填内容 */
    fun card(activity: Activity, title: String?, build: LinearLayout.() -> Unit): LinearLayout {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(activity, R.drawable.card_white)
            setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 10) }
        }
        if (title != null) {
            box.addView(TextView(activity).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.app_text))
                setPadding(0, 0, 0, dp(activity, 4))
            })
        }
        box.build()
        return box
    }

    /** 卡片正文：12sp、三级文字色、行距 +2dp */
    fun bodyText(activity: Activity, text: String): TextView = TextView(activity).apply {
        this.text = text
        textSize = 12f
        setTextColor(AppColors.c(R.color.app_text_3))
        setLineSpacing(dp(activity, 2).toFloat(), 1f)
    }

    /** 卡片内分隔线：1dp、上方留 2dp */
    fun divider(activity: Activity): View = View(activity).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(activity, 1)
        ).apply { topMargin = dp(activity, 2) }
        setBackgroundColor(AppColors.c(R.color.app_sep))
    }
}
