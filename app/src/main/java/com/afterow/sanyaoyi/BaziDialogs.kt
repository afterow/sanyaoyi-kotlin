package com.afterow.sanyaoyi

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.TextPaint
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.bazi.FlowLayout
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen

/**
 * 八字页的说明弹窗：神煞释义、十神释义、长条目信息面板。
 *
 * 从 [BaziUiRenderer] 拆出。弹窗只是「点一下看解释」，不参与主表格排版，
 * 单独成文件后渲染器专注在单元格富文本上。
 */

    /** 神煞释义弹窗 */
    fun BaziUiRenderer.showShenShaDialog(name: String) {
        val detail = ShenSha.desc(name)
        val comment = detail?.comment?.takeIf { it.isNotBlank() } ?: ShenSha.describe(name)
        val sections = mutableListOf<Pair<String, String>>()
        if (comment.isNotBlank()) sections += "问真精评" to comment
        detail?.classic?.takeIf { it.isNotBlank() }?.let { sections += "古诀" to it }
        val ruleAndDetail = buildString {
            detail?.rule?.takeIf { it.isNotBlank() }?.let {
                append(it)
                if (!detail.detail.isNullOrBlank()) append("\n\n")
            }
            detail?.detail?.takeIf { it.isNotBlank() }?.let { append(it) }
        }.trim()
        if (ruleAndDetail.isNotBlank()) sections += "查法" to ruleAndDetail
        if (sections.isEmpty()) {
            sections += "说明" to "${ShenSha.kindOf(name)} · ${ShenSha.categoryOf(name)}"
        }
        showInfoDialog(name, sections)
    }

    /** 本命神煞总览 */
    fun BaziUiRenderer.showShenShaListDialog(names: List<String>) {
        val density = context.resources.displayMetrics.density
        fun BaziUiRenderer.dp(v: Int) = (v * density).toInt()
        val dialogRef = arrayOfNulls<AlertDialog>(1)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card_white)
            setPadding(dp(18), dp(14), dp(18), dp(12))
        }
        card.addView(TextView(context).apply {
            text = "本命神煞（${names.size}）"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.c_8d6e2f))
            gravity = Gravity.CENTER
        })
        val list = FlowLayout(context).apply {
            horizontalGap = 14.dp()
            verticalGap = 8.dp()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        names.forEach { name ->
            list.addView(TextView(context).apply {
                text = name
                textSize = 12.5f
                setTextColor(ShenSha.colorOf(name))
                setPadding(0, dp(2), 0, dp(2))
                setOnClickListener {
                    dialogRef[0]?.dismiss()
                    showShenShaDialog(name)
                }
            })
        }
        card.addView(MaxHeightScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            maxHeightPx = dp(360)
            addView(list)
        })
        card.addView(TextView(context).apply {
            text = "点击神煞名查看详情"
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(baziInk3())
            setPadding(0, dp(10), 0, dp(2))
        })
        val dialog = AlertDialog.Builder(context).setView(card).create()
        dialogRef[0] = dialog
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(
            (context.resources.displayMetrics.widthPixels * 0.86f).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    /** 十神释义弹窗 */
    fun BaziUiRenderer.showShiShenDialog(name: String) {
        val detail = ShiShen.desc(name)
        val sections = mutableListOf<Pair<String, String>>()
        detail?.tip?.takeIf { it.isNotBlank() }?.let { sections += "问真精评" to it }
        detail?.classic?.takeIf { it.isNotBlank() }?.let { sections += "古诀" to it }
        detail?.detail?.takeIf { it.isNotBlank() }?.let { sections += "十神功能" to it }
        if (sections.isEmpty()) {
            sections += "说明" to "十神之一，主${ShiShen.categoryOf(name)}之事"
        }
        showInfoDialog(name, sections)
    }

    /** 问真同款说明弹窗：居中标题、右上关闭、金色小节标题、底部免责声明 */
    fun BaziUiRenderer.showInfoDialog(title: String, sections: List<Pair<String, String>>) {
        val density = context.resources.displayMetrics.density
        fun BaziUiRenderer.dp(v: Int) = (v * density).toInt()
        val dialogRef = arrayOfNulls<AlertDialog>(1)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card_white)
            setPadding(dp(18), dp(14), dp(18), dp(12))
        }

        val header = FrameLayout(context)
        header.addView(TextView(context).apply {
            text = title
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.c_8d6e2f))
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
            )
        })
        header.addView(TextView(context).apply {
            text = "✕"
            textSize = 15f
            setTextColor(baziInk3())
            setPadding(dp(8), dp(2), dp(2), dp(6))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            )
            setOnClickListener { dialogRef[0]?.dismiss() }
        })
        card.addView(header)

        card.addView(View(context).apply {
            setBackgroundColor(baziSep())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
            ).apply { topMargin = dp(6) }
        })

        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        sections.forEach { (label, text) ->
            if (text.isBlank()) return@forEach
            body.addView(TextView(context).apply {
                this.text = label
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(baziGold())
                setPadding(0, dp(12), 0, dp(2))
            })
            body.addView(TextView(context).apply {
                this.text = text
                textSize = 13f
                setTextColor(baziInk())
                setLineSpacing(dp(4).toFloat(), 1f)
            })
        }
        body.addView(TextView(context).apply {
            text = "当前内容信息仅供娱乐使用，不等于专业测评，不代表价值评判，无任何现实指导意义，仅供娱乐参考。"
            textSize = 10.5f
            setTextColor(baziInk3())
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(14), 0, dp(4))
        })

        val scroll = MaxHeightScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            maxHeightPx = dp(430)
            addView(body)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        card.addView(scroll)

        val dialog = AlertDialog.Builder(context).setView(card).create()
        dialogRef[0] = dialog
        dialog.show()
        val screenWidth = context.resources.displayMetrics.widthPixels
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((screenWidth * 0.86f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    /** 内容不足时收缩、超过上限时才滚动的 ScrollView */

internal class MaxHeightScrollView(context: Context) : ScrollView(context) {
        var maxHeightPx: Int = 900
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val capped = View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, capped)
        }
    }

    /** 神煞名可点，点开只显示这一条 */
    internal class ShenShaClickSpan(
        private val renderer: BaziUiRenderer,
        private val name: String
    ) : ClickableSpan() {
        override fun onClick(widget: View) = renderer.showShenShaDialog(name)
        override fun updateDrawState(ds: TextPaint) {
            ds.color = ShenSha.colorOf(name)
            ds.isUnderlineText = false
        }
    }
