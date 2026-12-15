package com.afterow.sanyaoyi

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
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
import androidx.core.content.ContextCompat
import com.afterow.sanyaoyi.bazi.FlowLayout
import com.afterow.sanyaoyi.utils.BaziTextUtils
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen

/**
 * 八字页的纯 UI 渲染：语义色、Spannable 富文本、说明弹窗。
 *
 * 只依赖 Context，不持有任何排盘业务状态——状态在 BaziViewModel。
 * 从 BaziActivity 抽出，降低 Activity 体积并让展示逻辑可复用。
 */
class BaziUiRenderer(private val context: Context) {

    // ---------------- 语义色与尺寸 ----------------
    fun baziInk(): Int = ContextCompat.getColor(context, R.color.bazi_ink)
    fun baziInk2(): Int = ContextCompat.getColor(context, R.color.bazi_ink2)
    fun baziInk3(): Int = ContextCompat.getColor(context, R.color.bazi_ink3)
    fun baziSep(): Int = ContextCompat.getColor(context, R.color.bazi_sep)
    fun baziGold(): Int = ContextCompat.getColor(context, R.color.bazi_gold)
    fun baziFocusBg(): Int = ContextCompat.getColor(context, R.color.bazi_focus_bg)
    fun baziFocusStroke(): Int = ContextCompat.getColor(context, R.color.bazi_focus_stroke)
    fun baziGreen(): Int = ContextCompat.getColor(context, R.color.bazi_green)
    fun baziRed(): Int = ContextCompat.getColor(context, R.color.bazi_red)

    fun elementColor(element: String): Int = ElementColors.of(
        element,
        (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    )

    fun Int.dp(): Int = (this * context.resources.displayMetrics.density).toInt()

    private fun branchElement(branch: String): String = BaziTextUtils.branchElement(branch)

    // ---------------- Spannable 富文本 ----------------

    /** 干支大字 + 右侧小号十神 */
    fun markCell(main: String, mainColor: Int, mark: String): CharSequence {
        val builder = SpannableStringBuilder()
        builder.append(main)
        builder.setSpan(
            ForegroundColorSpan(mainColor), 0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        builder.setSpan(
            StyleSpan(Typeface.BOLD), 0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        if (mark.isNotEmpty()) {
            val start = builder.length
            builder.append(mark)
            builder.setSpan(
                ForegroundColorSpan(baziInk3()), start, builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(
                RelativeSizeSpan(0.46f), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }

    /** 藏干：每行「藏干 + 十神」 */
    fun hiddenStemCell(pillar: com.tyme.sixtycycle.SixtyCycle, dayStem: com.tyme.sixtycycle.HeavenStem): CharSequence {
        val builder = SpannableStringBuilder()
        pillar.earthBranch.hideHeavenStems.forEachIndexed { index, hidden ->
            if (index > 0) builder.append("\n")
            val start = builder.length
            builder.append(hidden.heavenStem.name)
            builder.setSpan(
                ForegroundColorSpan(elementColor(hidden.heavenStem.element.name)),
                start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            val starStart = builder.length
            builder.append(dayStem.getTenStar(hidden.heavenStem).name)
            builder.setSpan(
                ForegroundColorSpan(baziInk()), starStart, builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(
                RelativeSizeSpan(0.8f), starStart, builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }

    /** 地支按各自五行着色（空亡等） */
    fun branchColoredText(branches: List<String>): CharSequence {
        val builder = SpannableStringBuilder()
        branches.forEach { name ->
            val start = builder.length
            builder.append(name)
            builder.setSpan(
                ForegroundColorSpan(elementColor(branchElement(name))),
                start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }

    /** 纳音按纳音五行着色 */
    fun soundColoredText(sound: String): CharSequence {
        val element = sound.firstOrNull { it in "金木水火土" }?.toString() ?: ""
        val builder = SpannableStringBuilder(sound)
        if (element.isNotEmpty()) {
            builder.setSpan(
                ForegroundColorSpan(elementColor(element)),
                0, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }

    /** 每柱全部神煞竖排、逐条可点 */
    fun shenShaText(names: List<String>): CharSequence = shenShaSpanned(names, true)

    /** 折叠态每列只显示首位 */
    fun shenShaInline(names: List<String>): CharSequence =
        if (names.isEmpty()) "" else shenShaSpanned(names.take(1), false)

    private fun shenShaSpanned(names: List<String>, multiline: Boolean): CharSequence {
        val builder = SpannableStringBuilder()
        names.forEachIndexed { index, name ->
            if (index > 0 && multiline) builder.append("\n")
            val start = builder.length
            builder.append(name)
            builder.setSpan(
                ShenShaClickSpan(name), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }

    /** 干支按五行着色，纳音保持灰色 */
    fun coloredSign(sixty: com.tyme.sixtycycle.SixtyCycle, withSound: Boolean = true): CharSequence {
        val sb = SpannableStringBuilder()
        sb.append(sixty.heavenStem.name)
        sb.setSpan(
            ForegroundColorSpan(elementColor(sixty.heavenStem.element.name)),
            0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        val branchStart = sb.length
        sb.append(sixty.earthBranch.name)
        sb.setSpan(
            ForegroundColorSpan(elementColor(sixty.earthBranch.element.name)),
            branchStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        if (withSound) {
            val soundStart = sb.length
            sb.append("（").append(sixty.sound.name).append("）")
            sb.setSpan(
                ForegroundColorSpan(baziInk3()), soundStart, sb.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return sb
    }

    /** 起运文案：标签灰、数值暖褐、方向按五行色 */
    fun buildChildLimitText(
        childLimit: com.tyme.eightchar.ChildLimit,
        direction: String,
        startTime: java.time.LocalDateTime
    ): CharSequence {
        val label = baziInk2()
        val value = baziInk()
        val sb = SpannableStringBuilder()
        sb.append("起运：")
        sb.setSpan(ForegroundColorSpan(label), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append("出生后 ")
        sb.setSpan(ForegroundColorSpan(label), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        fun appendValue(text: String) {
            val start = sb.length
            sb.append(text)
            sb.setSpan(
                ForegroundColorSpan(value), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        if (childLimit.yearCount > 0) appendValue("${childLimit.yearCount}年")
        if (childLimit.monthCount > 0) appendValue("${childLimit.monthCount}月")
        appendValue("${childLimit.dayCount}天")
        appendValue("（$direction）")
        sb.append("\n")
        sb.append("交运：")
        sb.setSpan(ForegroundColorSpan(label), sb.length - 3, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        appendValue("${startTime.year}年${startTime.monthValue}月${startTime.dayOfMonth}日")
        return sb
    }

    /** 司令：标签深灰，干按金褐色 */
    fun buildCommanderText(commander: com.tyme.sixtycycle.HeavenStem?): CharSequence {
        val sb = SpannableStringBuilder("司令：")
        sb.setSpan(ForegroundColorSpan(baziInk()), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (commander != null) {
            val start = sb.length
            sb.append(commander.name)
            sb.setSpan(
                ForegroundColorSpan(baziGold()), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return sb
    }

    // ---------------- 说明弹窗 ----------------

    /** 神煞释义弹窗 */
    fun showShenShaDialog(name: String) {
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
    fun showShenShaListDialog(names: List<String>) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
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
    fun showShiShenDialog(name: String) {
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
    fun showInfoDialog(title: String, sections: List<Pair<String, String>>) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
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
    private class MaxHeightScrollView(context: Context) : ScrollView(context) {
        var maxHeightPx: Int = 900
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val capped = View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, capped)
        }
    }

    /** 神煞名可点，点开只显示这一条 */
    private inner class ShenShaClickSpan(private val name: String) : ClickableSpan() {
        override fun onClick(widget: View) = showShenShaDialog(name)
        override fun updateDrawState(ds: TextPaint) {
            ds.color = ShenSha.colorOf(name)
            ds.isUnderlineText = false
        }
    }
}
