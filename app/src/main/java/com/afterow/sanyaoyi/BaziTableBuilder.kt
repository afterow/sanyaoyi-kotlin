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
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.GanZhiRelation
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.BaziTextUtils
import com.tyme.enums.Gender
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle
import java.time.LocalDate

/**
 * 八字表格构建模块。
 *
 * 从 BaziActivity 抽出的命盘/细盘表格构建逻辑，以 BaziActivity 扩展函数形式承载：
 * 方法体保持原样，receiver 即 Activity，读取的状态通过 internal 可见性访问。
 * 这样把约 600 行视图组装代码从 Activity 主体移出，Activity 只保留生命周期与事件分发。
 */

internal fun BaziActivity.buildBasicTable() {
    val table = binding.baziTable
    table.removeAllViews()
    val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
    // 胎命身：问真把 身宫、命宫、胎元 排在四柱左侧
    val fetalPillars = if (fetalBodyMode) {
        listOf(eightChar.bodySign, eightChar.ownSign, eightChar.fetalOrigin)
    } else emptyList()
    val columns = fetalPillars + pillars
    val fetalCount = fetalPillars.size
    val dayIdx = fetalCount + 2
    val headers = listOf("身宫", "命宫", "胎元").take(fetalCount) +
        listOf("年柱", "月柱", "日柱", "时柱")
    val dayStem = baseStem
    val isMale = gender == Gender.MAN
    val stemSize = if (columns.size > 5) 19f else 21f
    val pick = taijiPicking

    addRow(
        table, "日期",
        headers.map { BaziCell(it, 10f, baziInk3()) }
    )
    val masterIdx = masterColumnIndex(columns, dayIdx)
    val tenStars = columns.mapIndexed { index, pillar ->
        if (index == masterIdx) (if (isMale) "元男" else "元女")
        else dayStem.getTenStar(pillar.heavenStem).name
    }
    addRow(
        table, "十神",
        tenStars.mapIndexed { index, tenStar ->
            BaziCell(tenStar, 10.5f, if (index == masterIdx) baziInk3() else baziInk2())
        },
        onCellClick = { index ->
            val one = tenStars.getOrNull(index) ?: return@addRow
            if (one == "元男" || one == "元女") return@addRow
            showShiShenDialog(one)
        }
    )
    addRow(
        table, "天干",
        columns.map {
            BaziCell(
                it.heavenStem.name,
                stemSize,
                elementColor(it.heavenStem.element.name),
                true,
                mark = !isDayMaster && it.heavenStem.name == dayStem.name
            )
        },
        onCellClick = if (pick) {
            { index -> pickStem(columns[index].heavenStem) }
        } else null
    )
    addRow(
        table, "地支",
        columns.map {
            BaziCell(
                it.earthBranch.name,
                stemSize,
                elementColor(it.earthBranch.element.name),
                true
            )
        }
    )
    addHiddenRow(table, columns, dayStem, pick)
    addRow(
        table, "星运",
        columns.map { BaziCell(dayStem.getTerrain(it.earthBranch).name, 11f, baziInk()) }
    )
    addRow(
        table, "自坐",
        columns.map {
            BaziCell(it.heavenStem.getTerrain(it.earthBranch).name, 11f, baziInk())
        }
    )
    addRow(
        table, "空亡",
        columns.map { BaziCell(branchColoredText(it.extraEarthBranches.map { b -> b.name }), 10f, baziInk()) }
    )
    addRow(
        table, "纳音",
        columns.map { BaziCell(soundColoredText(it.sound.name), 9.5f, baziInk()) }
    )

    val shenSha = if (fetalCount == 0) {
        ShenSha.calculate(eightChar, gender == Gender.MAN)
    } else {
        // extras 依次为 胎元、命宫、身宫，按 身宫/命宫/胎元 顺序取用
        val withFetal = ShenSha.calculateWith(
            eightChar,
            listOf(eightChar.fetalOrigin, eightChar.ownSign, eightChar.bodySign),
            gender == Gender.MAN
        )
        listOf(
            withFetal.getOrElse(6) { emptyList() },
            withFetal.getOrElse(5) { emptyList() },
            withFetal.getOrElse(4) { emptyList() }
        ) + withFetal.take(4)
    }
    shenShaColumns = shenSha
    addRow(
        table,
        "神煞",
        columns.indices.map { index ->
            BaziCell(
                shenShaText(shenSha.getOrElse(index) { emptyList() }),
                8f,
                baziGold(),
                verticalTop = true
            )
        },
        onCellClick = null,
        labelWidthDp = if (fetalCount > 0) 34 else 50,
        linked = true
    )
    addWideRow(table, "十神", tenStarSummary())
    val allShenSha = shenSha.flatten()
    val ji = allShenSha.count { ShenSha.kindOf(it) == "吉神" }
    val xiong = allShenSha.count { ShenSha.kindOf(it) == "凶煞" }
    val other = allShenSha.size - ji - xiong
    addWideRow(table, "吉凶", "吉神 $ji · 凶煞 $xiong · 其他 $other")

    // 原局干支关系（问真基本排盘在神煞之后的三行）：天干、地支、整柱
    val relation = GanZhiRelation.calculate(pillars.map { it.name })
    addWideRow(table, "原局天干", relation.stems.joinToString("、"))
    addWideRow(table, "原局地支", relation.branches.joinToString("、"))
    addWideRow(table, "原局整柱", relation.pillars.joinToString("、"))
}

/** 元男/元女所在列：默认日柱，换太极点后跟着太极点那一柱走 */
internal fun BaziActivity.masterColumnIndex(columns: List<SixtyCycle>, dayPos: Int): Int =
    vm.masterColumnIndex(columns, dayPos)

/** 藏干行：平常按「干 + 十神」竖排；换太极点态每个藏干独立可点 */
internal fun BaziActivity.addHiddenRow(
    table: LinearLayout,
    columns: List<SixtyCycle>,
    dayStem: HeavenStem,
    pick: Boolean
) {
    if (!pick) {
        addRow(
            table, "藏干",
            columns.map { pillar ->
                BaziCell(hiddenStemCell(pillar, dayStem), 10f, baziInk2(), alignStart = true)
            },
            labelWidthDp = if (columns.size > 5) 34 else 40
        )
        return
    }
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.TOP
        minimumHeight = 28.dp()
    }
    row.addView(TextView(this).apply {
        text = "藏干"
        textSize = 11f
        setTextColor(baziInk3())
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(
            (if (columns.size > 5) 34 else 40).dp(), LinearLayout.LayoutParams.WRAP_CONTENT
        )
    })
    columns.forEach { pillar ->
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            setPadding(3.dp(), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        pillar.earthBranch.hideHeavenStems.forEach { hidden ->
            val stem = hidden.heavenStem
            val marked = !isDayMaster && stem.name == dayStem.name
            cell.addView(TextView(this).apply {
                text = stem.name
                textSize = 11f
                gravity = Gravity.CENTER
                if (marked) {
                    setTextColor(AppColors.c(R.color.c_fffbf2))
                    background = getDrawable(R.drawable.bg_taiji_mark)
                    setPadding(7.dp(), 1.dp(), 7.dp(), 1.dp())
                } else {
                    setTextColor(elementColor(stem.element.name))
                    setPadding(3.dp(), 1.dp(), 3.dp(), 1.dp())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 1.dp()
                    bottomMargin = 1.dp()
                }
                isClickable = true
                setOnClickListener { pickStem(stem) }
            })
        }
        row.addView(cell)
    }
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

/** 专业细盘：四柱 + 当前大运、流年、流月，八列并排 */
internal fun BaziActivity.buildDetailTable() {
    val table = binding.baziTable
    table.removeAllViews()
    val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
    val dayStem = baseStem
    val isMale = gender == Gender.MAN

    val decade = decades.getOrNull(decadeIndex)
    val year = years.getOrNull(yearIndex)
    val month = year?.months?.getOrNull(monthIndex)
    val dayFortune = if (monthIndex >= 0) days.getOrNull(dayIndex) else null
    val extras = listOfNotNull(
        decade?.sixtyCycle, year?.sixtyCycle, month?.sixtyCycle, dayFortune?.sixtyCycle
    )
    val columns = pillars + extras
    val headers = listOf("年柱", "月柱", "日柱", "时柱", "大运", "流年", "流月", "流日")
        .take(4 + extras.size)

    addRow(
        table, "日期",
        headers.map { BaziCell(it, 10f, baziInk3()) }
    )

    // 岁年：四柱留空，大运显示起运年龄与起始年，流年显示虚岁与年份
    val ageCells = mutableListOf<BaziCell>()
    repeat(4) { ageCells += BaziCell("", 10f, baziInk3()) }
    ageCells += BaziCell(
        decade?.let { "${it.startAge}岁\n${it.startSixtyCycleYear.year}" } ?: "",
        9f, baziInk3()
    )
    ageCells += BaziCell(
        year?.let { "${it.year - birthTime.year + 1}岁\n${it.year}" } ?: "",
        9f, baziInk3()
    )
    if (month != null) {
        ageCells += BaziCell(
            "${BaziActivity.TERMS.getOrElse(monthIndex) { "" }}\n${month.sixtyCycle.earthBranch.name}月",
            9f, baziInk3()
        )
    }
    if (dayFortune != null) {
        ageCells += BaziCell(
            "${dayFortune.solarDay.month}/${dayFortune.solarDay.day}\n日",
            9f, baziInk3()
        )
    }
    addRow(table, "岁年", ageCells)

    val masterIdx = masterColumnIndex(columns, 2)
    val detailTenStars = columns.mapIndexed { index, pillar ->
        if (index == masterIdx) (if (isMale) "元男" else "元女")
        else dayStem.getTenStar(pillar.heavenStem).name
    }
    addRow(
        table, "十神",
        detailTenStars.mapIndexed { index, tenStar ->
            BaziCell(tenStar, 10f, if (index == masterIdx) baziInk3() else baziInk2())
        },
        onCellClick = { index ->
            val one = detailTenStars.getOrNull(index) ?: return@addRow
            if (one == "元男" || one == "元女") return@addRow
            showShiShenDialog(one)
        }
    )

    addRow(
        table, "天干",
        columns.mapIndexed { index, pillar ->
            BaziCell(
                pillar.heavenStem.name,
                if (index < 4) 21f else 19f,
                elementColor(pillar.heavenStem.element.name),
                true,
                mark = !isDayMaster && pillar.heavenStem.name == dayStem.name
            )
        },
        onCellClick = if (taijiPicking) {
            { index -> pickStem(columns[index].heavenStem) }
        } else null
    )

    addRow(
        table, "地支",
        columns.mapIndexed { index, pillar ->
            BaziCell(
                pillar.earthBranch.name,
                if (index < 4) 21f else 19f,
                elementColor(pillar.earthBranch.element.name),
                true
            )
        }
    )

    addHiddenRow(table, columns, dayStem, taijiPicking)

    addRow(
        table, "星运",
        columns.map { BaziCell(dayStem.getTerrain(it.earthBranch).name, 11f, baziInk()) }
    )
    addRow(
        table, "自坐",
        columns.map {
            BaziCell(it.heavenStem.getTerrain(it.earthBranch).name, 11f, baziInk())
        }
    )
    addRow(
        table, "空亡",
        columns.map {
            BaziCell(
                it.extraEarthBranches.joinToString("") { branch -> branch.name },
                10f,
                baziInk()
            )
        }
    )
    addRow(
        table, "纳音",
        columns.map { BaziCell(soundColoredText(it.sound.name), 9.5f, baziInk()) }
    )

    val shenSha = ShenSha.calculateWith(eightChar, extras, gender == Gender.MAN)
    detailShenShaData = columns.indices.map { index -> shenSha.getOrElse(index) { emptyList() } }
    addRow(
        table,
        if (detailShenShaExpanded) "神煞 ▴" else "神煞 ▾",
        columns.indices.map { index ->
            BaziCell(
                if (detailShenShaExpanded) shenShaText(detailShenShaData[index])
                else shenShaInline(detailShenShaData[index]),
                8.5f,
                baziGold(),
                verticalTop = true
            )
        },
        onCellClick = null,
        onLabelClick = {
            detailShenShaExpanded = !detailShenShaExpanded
            refreshDetailShenShaRow()
        },
        outLabel = { detailShenShaLabel = it },
        outCells = detailShenShaCells,
        linked = true
    )
    buildFortuneHint()
}


/** 天克地冲提示：流年与四柱、大运逐一对照 */
internal fun BaziActivity.buildFortuneHint() {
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
    linked: Boolean = false
) {
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = if (cells.any { it.alignStart || it.verticalTop }) Gravity.TOP else Gravity.CENTER_VERTICAL
        minimumHeight = 28.dp()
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

