package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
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
import com.afterow.sanyaoyi.glossary.Glossary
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
        // 补判的神煞不是问真口径，标题不再挂「问真」
        val commentTitle = if (name in ShenSha.EXTRA_NAMES) "精评" else "问真精评"
        if (comment.isNotBlank()) sections += commentTitle to comment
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
        showInfoDialog(name, sections, term = name)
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
        showInfoDialog(name, sections, term = name)
    }

    /**
     * 术语索引页统一入口：神煞、十神走各自释义弹窗，命理结构词只有古籍原文。
     */
    fun BaziUiRenderer.showTermDialog(term: String) {
        when {
            ShenSha.ALL_NAMES.contains(term) -> showShenShaDialog(term)
            ShiShen.categoryOf(term).isNotEmpty() -> showShiShenDialog(term)
            else -> showInfoDialog(term, emptyList(), term)
        }
    }

    /**
     * 问真同款说明弹窗：居中标题、右上关闭、金色小节标题、底部免责声明。
     *
     * @param term 盘面术语名。传入且本机古籍库收录了该术语时，底部追加「古籍原文」小节，
     *             每条出处可点，直达阅读器对应段落（注脚即入口）。
     */
    fun BaziUiRenderer.showInfoDialog(
        title: String,
        sections: List<Pair<String, String>>,
        term: String? = null
    ) {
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

        // 注脚即入口：本机古籍库里有这个术语的原文，就列出来，点按跳读到那一段
        if (term != null) {
            appendClassicSources(body, term, dialogRef)
        }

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

    /**
     * 弹窗底部的「古籍原文」小节：列出本机古籍库里这个术语的原文出处。
     * 每条显示「《书名》· 章节」+ 摘句 + 「读原文 ›」，点按关弹窗并跳到阅读器对应段落。
     */
    private fun BaziUiRenderer.appendClassicSources(
        body: LinearLayout,
        term: String,
        dialogRef: Array<AlertDialog?>
    ) {
        val sources = Glossary.sources(term)
        if (sources.isEmpty()) return
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        body.addView(TextView(context).apply {
            text = "古籍原文 · ${sources.size} 处"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(baziGold())
            setPadding(0, dp(14), 0, dp(2))
        })

        sources.forEach { source ->
            body.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                setPadding(0, dp(8), 0, dp(7))
                setOnClickListener {
                    dialogRef[0]?.dismiss()
                    openBookAt(source, term)
                }
                addView(TextView(context).apply {
                    text = source.label
                    textSize = 12f
                    setTextColor(baziGold())
                })
                addView(TextView(context).apply {
                    text = "「${source.snippet}」"
                    textSize = 12.5f
                    setTextColor(baziInk2())
                    setLineSpacing(dp(4).toFloat(), 1f)
                    setPadding(0, dp(3), 0, 0)
                })
                addView(TextView(context).apply {
                    text = "读原文 ›"
                    textSize = 11f
                    setTextColor(baziGold())
                    setPadding(0, dp(4), 0, 0)
                })
            })
            body.addView(View(context).apply {
                setBackgroundColor(baziSep())
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            })
        }

        body.addView(TextView(context).apply {
            text = "引文由本机古籍库检索所得，点按直达原文段落。"
            textSize = 10.5f
            setTextColor(baziInk3())
            setPadding(0, dp(8), 0, 0)
        })
    }

    /** 打开阅读器并定位到该出处（context 可能是 Activity，也可能只是应用上下文） */
    private fun BaziUiRenderer.openBookAt(source: Glossary.Source, term: String) {
        val anchor = source.anchor.ifBlank { term }
        val intent = BookReaderActivity.createIntent(context, source.book, source.offset, anchor)
        if (context !is android.app.Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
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
