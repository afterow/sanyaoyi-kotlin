package com.afterow.sanyaoyi

import android.text.TextUtils
import android.text.method.LinkMovementMethod
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.afterow.sanyaoyi.databinding.ActivityBaziBinding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.GanZhiRelation
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.BaziTextUtils
import com.tyme.enums.Gender
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle
import java.time.LocalDate

/** 五行旺衰：当令者旺、我生者相、生我者休、克我者囚、我克者死。 */

/** 八字表格的通用单元格/文本工具与入口按钮构建。 */
/** 神煞下方的入口按钮：点击进入独立「干支关系图」页面 */
internal fun BaziActivity.buildRelationGraphEntry(
    table: LinearLayout,
    cycles: List<String>,
    headers: List<String>
) {
    val btn = TextView(this).apply {
        text = "干支关系图  ›"
        textSize = 12.5f
        setTextColor(baziGold())
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = android.view.Gravity.CENTER_VERTICAL
        setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
        background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 10.dp().toFloat()
            setColor(baziCardBg())
            setStroke(1.dp(), baziSep())
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 8.dp() }
        isClickable = true
        setOnClickListener {
            startActivity(RelationGraphActivity.createIntent(this@buildRelationGraphEntry, cycles, headers))
        }
    }
    table.addView(btn)
}

/** 细盘表格卡片底色 */
internal fun BaziActivity.baziCardBg(): Int = AppColors.c(R.color.bazi_card)



/** 天克地冲提示：流年与四柱、大运逐一对照 */
internal fun BaziActivity.buildFortuneHint() {
    // 「流运合冲」开关控制流年提示条
    if (!PaipanPrefs.major(this, "tend_relation")) {
        binding.detailHintText.visibility = View.GONE
        return
    }
    if (years.getOrNull(yearIndex) == null) {
        binding.detailHintText.visibility = View.GONE
        return
    }
    val hits = vm.fortuneHintHits()
    val body = if (hits.isEmpty()) "流年与四柱、大运无冲克" else hits.joinToString("、")
    val builder = SpannableStringBuilder("流年提示：")
    builder.setSpan(
        ForegroundColorSpan(baziInk3()), 0, builder.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    val start = builder.length
    builder.append(body)
    builder.setSpan(
        ForegroundColorSpan(if (hits.isEmpty()) baziInk() else baziRed()),
        start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    binding.detailHintText.text = builder
    binding.detailHintText.visibility = View.VISIBLE
}


/** 十神分组统计：比劫 / 食伤 / 财 / 官杀 / 印 */
internal fun BaziActivity.tenStarSummary(): String = vm.tenStarSummary()

/** 整行宽的一行说明，用于十神统计这类汇总信息 */
internal fun BaziActivity.addWideRow(table: LinearLayout, label: String, text: CharSequence) {
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = 28.dp()
    }
    row.addView(TextView(this).apply {
        this.text = label
        textSize = 11f
        setTextColor(baziInk3())
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(40.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
    })
    row.addView(TextView(this).apply {
        this.text = text
        textSize = 10.5f
        setTextColor(baziInk2())
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setPadding(6.dp(), 0, 0, 0)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    })
    table.addView(row)
    table.addView(View(this).apply {
        setBackgroundColor(baziSep())
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()
        ).apply {
            topMargin = 4.dp()
            bottomMargin = 4.dp()
        }
    })
}


/** 地支十神简写，取本气藏干 */
internal fun BaziActivity.branchStarShort(branch: com.tyme.sixtycycle.EarthBranch, dayStem: HeavenStem): String {
    val hidden = branch.hideHeavenStems.firstOrNull()?.heavenStem ?: return ""
    return tenStarShort(dayStem.getTenStar(hidden).name)
}

/** 十神简写：问真在干支旁只写一个字 */
internal fun BaziActivity.tenStarShort(name: String): String = BaziTextUtils.tenStarShort(name)

/** 干支大字 + 右侧小号十神，跟随问真细盘的写法 */
internal fun BaziActivity.markCell(main: String, mainColor: Int, mark: String): CharSequence =
    ui.markCell(main, mainColor, mark)

/** 藏干：每行「藏干 + 十神」，与问真一致 */
internal fun BaziActivity.hiddenStemCell(pillar: SixtyCycle, dayStem: HeavenStem): CharSequence =
    ui.hiddenStemCell(pillar, dayStem)


/** 地支按各自五行着色（空亡等） */
internal fun BaziActivity.branchColoredText(branches: List<String>): CharSequence =
    ui.branchColoredText(branches)

/** 纳音按纳音五行着色 */
internal fun BaziActivity.soundColoredText(sound: String): CharSequence = ui.soundColoredText(sound)

internal fun BaziActivity.branchElement(branch: String): String = BaziTextUtils.branchElement(branch)

internal fun BaziActivity.shenShaSpanned(names: List<String>, multiline: Boolean): CharSequence =
    if (multiline) ui.shenShaText(names) else ui.shenShaInline(names)

/** 折叠态每列只显示首位 */
internal fun BaziActivity.shenShaInline(names: List<String>): CharSequence = ui.shenShaInline(names)

/** 专业细盘：神煞行展开／收起 */
internal fun BaziActivity.refreshDetailShenShaRow() {
    detailShenShaLabel?.text = if (detailShenShaExpanded) "神煞 ▴" else "神煞 ▾"
    detailShenShaCells.forEachIndexed { index, view ->
        val names = detailShenShaData.getOrNull(index) ?: emptyList()
        if (detailShenShaExpanded) {
            view.isSingleLine = false
            view.maxLines = Int.MAX_VALUE
            view.ellipsize = null
            view.textSize = 8.5f
            view.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            view.text = shenShaText(names)
        } else {
            view.text = shenShaInline(names)
            view.maxLines = 1
            view.isSingleLine = false
            view.ellipsize = null
            view.textSize = 8.5f
            view.gravity = Gravity.CENTER
        }
    }
}

/** 每柱全部神煞竖排、逐条可点 */
internal fun BaziActivity.shenShaText(names: List<String>): CharSequence = ui.shenShaText(names)

internal fun BaziActivity.cellText(cell: BaziCell): CharSequence {
    if (cell.sub.isNullOrEmpty()) return cell.text
    val builder = SpannableStringBuilder()
    val start = builder.length
    builder.append(cell.text)
    builder.setSpan(
        ForegroundColorSpan(cell.color), start, builder.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    builder.append("\n")
    val subStart = builder.length
    builder.append(cell.sub)
    builder.setSpan(
        ForegroundColorSpan(if (cell.subColor == 0) baziInk2() else cell.subColor),
        subStart,
        builder.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    builder.setSpan(
        RelativeSizeSpan(0.58f), subStart, builder.length,
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    )
    return builder
}

internal fun BaziActivity.hiddenStemText(pillar: SixtyCycle): CharSequence {
    val builder = SpannableStringBuilder()
    pillar.earthBranch.hideHeavenStems.forEachIndexed { index, hide ->
        if (index > 0) builder.append("\n")
        val start = builder.length
        builder.append(hide.heavenStem.name + hide.heavenStem.element.name)
        builder.setSpan(
            ForegroundColorSpan(elementColor(hide.heavenStem.element.name)),
            start,
            builder.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
    return builder
}

internal fun BaziActivity.addRow(
    table: LinearLayout,
    label: String,
    cells: List<BaziCell>,
    onCellClick: ((Int) -> Unit)? = null,
    onLabelClick: (() -> Unit)? = null,
    outLabel: ((TextView) -> Unit)? = null,
    outCells: MutableList<TextView>? = null,
    labelWidthDp: Int = 40,
    linked: Boolean = false,
    relationDrawable: RelationDrawable? = null
) {
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = if (cells.any { it.alignStart || it.verticalTop }) Gravity.TOP else Gravity.CENTER_VERTICAL
        minimumHeight = 28.dp()
        // 干支关系连线：为有连线的行加留白，避免压到干支字；天干线在顶部、地支线在底部
        // 留白高度随关系线层数增长，保证分层后的多条线都被完整绘制、互不重叠
        if (relationDrawable != null) {
            val relPad = relationDrawable.requiredPaddingPx()
            if (relationDrawable.above) setPadding(0, relPad, 0, 0)
            else setPadding(0, 0, 0, relPad)
            background = relationDrawable
        }
    }
    val labelView = TextView(this).apply {
        text = label
        textSize = 11f
        setTextColor(baziInk3())
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(
            labelWidthDp.dp(), LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }
    row.addView(labelView)
    outLabel?.invoke(labelView)
    if (onLabelClick != null) {
        labelView.isClickable = true
        labelView.setOnClickListener { onLabelClick() }
    }
    outCells?.clear()
    cells.forEachIndexed { cellIndex, cell ->
        val view = TextView(this).apply {
            text = cellText(cell)
            textSize = cell.size
            gravity = when {
                cell.alignStart -> Gravity.START or Gravity.TOP
                cell.verticalTop -> Gravity.CENTER_HORIZONTAL or Gravity.TOP
                else -> Gravity.CENTER
            }
            if (cell.alignStart) setPadding(4.dp(), 1.dp(), 0, 0)
            setTextColor(cell.color)
            if (cell.bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.12f)
            if (cell.mark) {
                background = getDrawable(R.drawable.bg_taiji_mark)
                setTextColor(AppColors.c(R.color.c_fffbf2))
                setPadding(11.dp(), 2.dp(), 11.dp(), 2.dp())
            } else if (cell.focus) {
                // 连线聚焦列：淡金底 + 圆角描边，标示当前聚焦柱
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = 6.dp().toFloat()
                    setColor(baziFocusBg())
                    setStroke(1.dp(), baziFocusStroke())
                }
                setPadding(2.dp(), 1.dp(), 2.dp(), 1.dp())
            }
            if (cell.singleLine) {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                isSingleLine = true
            }
            val params = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            if (cell.singleLine) {
                params.setMargins(1.dp(), 0, 1.dp(), 0)
            }
            if (!cell.mark) layoutParams = params
        }
        if (linked) {
            view.movementMethod = LinkMovementMethod.getInstance()
            view.highlightColor = Color.TRANSPARENT
        }
        if (cell.mark) {
            // 胶囊包一层容器，撑满列宽但只包住文字
            val box = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            }
            view.layoutParams = FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            box.addView(view)
            row.addView(box)
            outCells?.add(view)
            if (onCellClick != null) {
                box.isClickable = true
                box.setOnClickListener { onCellClick(cellIndex) }
            }
            return@forEachIndexed
        }
        row.addView(view)
        outCells?.add(view)
        if (onCellClick != null) {
            view.isClickable = true
            view.setOnClickListener { onCellClick(cellIndex) }
        }
    }
    table.addView(row)

    val divider = View(this).apply {
        setBackgroundColor(baziSep())
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()
        ).apply {
            topMargin = 4.dp()
            bottomMargin = 4.dp()
        }
    }
    table.addView(divider)
}
