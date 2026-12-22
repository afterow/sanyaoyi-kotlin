package com.afterow.sanyaoyi.widgets

import android.graphics.RectF
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.roundToInt

/**
 * 盘面释义浮层：按住某一位时贴在指边的那张小卡。
 *
 * 卡本身是 [R.layout.view_peek_card]（标题 + 「标签 值」若干行），
 * 由 [PeekOverlay] 负责挂到 Activity 的 content 上、按落点定位、抬手收起。
 *
 * 挂在 content 而不是 [android.widget.PopupWindow] 上，有两个原因：
 *  - 盘面在 ScrollView / ViewPager 里，PopupWindow 是独立窗口，截图测试取不到；
 *  - 浮层只在按住期间存在，挂 content 不抢事件，抬手即移除，不留窗口状态。
 */
class PeekOverlay(private val activity: FragmentActivity) {

    private val card: View = LayoutInflater.from(activity)
        .inflate(R.layout.view_peek_card, null, false)
    private val titleView: TextView = card.findViewById(R.id.peekTitle)
    private val rowsBox: LinearLayout = card.findViewById(R.id.peekRows)

    private val density = activity.resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).roundToInt()

    /** 当前是否已挂出（按压动画/手势判定需要区分「已显示」与「待显示」） */
    val isShowing: Boolean get() = card.parent != null

    /**
     * 贴着被按住的那一格显示释义卡（[anchor] 是该格的屏幕矩形）。
     *
     * 优先放在格子上方——卡片盖住的是卦头/上一排，被按住的这一格始终露着；
     * 上方不够高时翻到格子下方。横向以格心对齐并夹在屏幕内。
     */
    fun show(
        anchor: RectF,
        accent: Int,
        title: CharSequence,
        rows: List<Pair<CharSequence, CharSequence>>
    ) {
        bindRow(accent, title, rows)

        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (card.parent == null) {
            content.addView(
                card,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        // 先量一遍拿到实际宽高；宽度上限是 content 宽减两侧留白，长文案自动折行
        val maxWidth = (content.width - dp(24f)).coerceAtLeast(dp(120f))
        card.measure(
            View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val w = card.measuredWidth
        val h = card.measuredHeight
        card.layout(0, 0, w, h)

        val loc = IntArray(2)
        content.getLocationOnScreen(loc)
        val cellLeft = anchor.left - loc[0]
        val cellTop = anchor.top - loc[1]
        val cellBottom = anchor.bottom - loc[1]
        val cellCenterX = (anchor.left + anchor.right) / 2f - loc[0]

        val margin = dp(10f)
        val gap = dp(8f)
        val left = (cellCenterX - w / 2f)
            .coerceIn(margin.toFloat(), (content.width - w - margin).coerceAtLeast(margin).toFloat())
        // 先试格子上方（只遮卦头，不遮被按住的格）；顶部放不下再翻到格子下方
        var top = cellTop - h - gap
        if (top < margin) top = cellBottom + gap
        val bottomLimit = (content.height - h - margin).coerceAtLeast(margin).toFloat()
        top = top.coerceIn(margin.toFloat(), bottomLimit)

        card.translationX = left
        card.translationY = top
    }

    /** 收起浮层：直接从 content 移除，不保留视图引用之外的状态 */
    fun hide() {
        (card.parent as? ViewGroup)?.removeView(card)
    }

    /** 填内容：标题用所在爻位的强调色，行末值用主文字色 */
    private fun bindRow(
        accent: Int,
        title: CharSequence,
        rows: List<Pair<CharSequence, CharSequence>>
    ) {
        titleView.text = title
        titleView.setTextColor(accent)
        titleView.typeface = Typeface.DEFAULT_BOLD

        rowsBox.removeAllViews()
        val labelColor = AppColors.c(R.color.app_text_3)
        val valueColor = AppColors.c(R.color.app_text)
        rows.forEachIndexed { index, (label, value) ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                if (index > 0) setPadding(0, dp(3f), 0, 0)
            }
            row.addView(
                TextView(activity).apply {
                    text = label
                    textSize = 11f
                    setTextColor(labelColor)
                    layoutParams = LinearLayout.LayoutParams(dp(40f), ViewGroup.LayoutParams.WRAP_CONTENT)
                }
            )
            row.addView(
                TextView(activity).apply {
                    text = value
                    textSize = 12f
                    setTextColor(valueColor)
                }
            )
            rowsBox.addView(row)
        }
    }
}
