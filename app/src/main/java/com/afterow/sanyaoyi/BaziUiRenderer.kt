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
class BaziUiRenderer(internal val context: Context) {

    // ---------------- 语义色与尺寸 ----------------
    fun baziInk(): Int = AppColors.c(R.color.bazi_ink)
    fun baziInk2(): Int = AppColors.c(R.color.bazi_ink2)
    fun baziInk3(): Int = AppColors.c(R.color.bazi_ink3)
    fun baziSep(): Int = AppColors.c(R.color.bazi_sep)
    fun baziGold(): Int = AppColors.c(R.color.bazi_gold)
    fun baziFocusBg(): Int = AppColors.c(R.color.bazi_focus_bg)
    fun baziFocusStroke(): Int = AppColors.c(R.color.bazi_focus_stroke)
    fun baziGreen(): Int = AppColors.c(R.color.bazi_green)
    fun baziRed(): Int = AppColors.c(R.color.bazi_red)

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
                ShenShaClickSpan(this, name), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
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

}
