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

/** 八字表格构建（细盘：藏干、星运、自坐、空亡等）。 */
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
        // 藏干按柱居中对齐上面的天干地支（原 alignStart 左对齐 + 4dp 边距会让整串偏左，
        // 看起来没对准柱子）；用 verticalTop 保持水平居中 + 多行顶部对齐，与神煞行一致。
        addRow(
            table, "藏干",
            columns.map { pillar ->
                BaziCell(hiddenStemCell(pillar, dayStem), 10f, baziInk2(), verticalTop = true)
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
        // 换太极点态藏干同样按柱居中，与天干地支对齐
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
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
/** 细盘列：每列携带自身 header / 岁年格 / 神煞源索引，重排时整列一起搬运 */
private data class DetailColumn(
    val pillar: SixtyCycle,
    val header: String,
    val ageCell: BaziCell,
    val srcIndex: Int,      // ShenSha.calculateWith 结果中的源列索引；-1 表示无神煞（胎命身）
    val isNatal: Boolean,   // 四柱/胎命身=true（大字 21f），流运=false（19f）
    val isFetal: Boolean = false,  // 胎命身列：固定在最左侧，不参与四柱/流运重排
)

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
    val hourFortune = if (dayIndex >= 0 && PaipanPrefs.major(this, "scroll_time")) hours.getOrNull(hourIndex) else null

    // 「四柱流运格式」配置：整体块序、四柱序、流运序均由 PaipanPrefs 决定。
    val natalHeaders = listOf("年柱", "月柱", "日柱", "时柱")
    val natalCols = pillars.mapIndexed { i, p ->
        DetailColumn(p, natalHeaders[i], BaziCell("", 10f, baziInk3()), i, true)
    }
    // 胎命身：身宫/命宫/胎元，放最左侧（与基本盘一致），无神煞源（srcIndex=-1）
    val fetalCols = if (fetalBodyMode) {
        listOf(eightChar.bodySign, eightChar.ownSign, eightChar.fetalOrigin)
            .map { DetailColumn(it, "", BaziCell("", 10f, baziInk3()), -1, true, true) }
            .mapIndexed { i, col -> col.copy(header = listOf("身宫", "命宫", "胎元")[i]) }
    } else emptyList()
    val rawTend = listOfNotNull(
        decade?.let { Triple(it.sixtyCycle, "大运", "${it.startAge}岁\n${it.startSixtyCycleYear.year}") },
        year?.let { Triple(it.sixtyCycle, "流年", "${it.year - birthTime.year + 1}岁\n${it.year}") },
        month?.let { Triple(it.sixtyCycle, "流月",
            "${BaziActivity.TERMS.getOrElse(monthIndex) { "" }}\n${month.sixtyCycle.earthBranch.name}月") },
        dayFortune?.let { Triple(it.sixtyCycle, "流日",
            "${it.solarDay.month}/${it.solarDay.day}\n日") },
        hourFortune?.let { Triple(it.sixtyCycle, "流时",
            "${it.sixtyCycle.earthBranch.name}时") },
    )
    val extras = rawTend.map { it.first }
    val tendCols = rawTend.mapIndexed { i, t ->
        DetailColumn(t.first, t.second, BaziCell(t.third, 9f, baziInk3()), 4 + i, false)
    }
    val natalOrdered = if (PaipanPrefs.natalOrder(this) == PaipanPrefs.NATAL_TIME_FIRST)
        natalCols.asReversed() else natalCols
    val tendOrdered = if (PaipanPrefs.tendOrder(this) == PaipanPrefs.TEND_REVERSE)
        tendCols.asReversed() else tendCols
    val coreOrdered = if (PaipanPrefs.blockOrder(this) == PaipanPrefs.BLOCK_TEND_FIRST)
        tendOrdered + natalOrdered else natalOrdered + tendOrdered
    // 胎命身恒在最左；其余按配置重排
    val ordered = fetalCols + coreOrdered

    val columns = ordered.map { it.pillar }
    val headers = ordered.map { it.header }
    val ageCells = ordered.map { it.ageCell }
    // 日主（元男/元女）所在列：原日柱在重排后的新位置
    val dayPos = ordered.indexOfFirst { it.isNatal && it.srcIndex == 2 }.coerceAtLeast(0)

    // ---- 主体行：日期 / 岁年 / 十神 / 天干 / 地支 / 藏干（含聚焦连线） ----
    addDetailCoreRows(table, columns, headers, ageCells, ordered, dayStem, dayPos, isMale)

    // ---- 属性行与神煞：星运/自坐/空亡/纳音/旺衰、神煞、关系图入口、流年提示 ----
    addDetailAttributeRows(table, columns, headers, ordered, extras, dayStem)
}

/** 细盘主体行：日期、岁年、十神、天干、地支、藏干，含干支关系聚焦连线 */
private fun BaziActivity.addDetailCoreRows(
    table: LinearLayout,
    columns: List<SixtyCycle>,
    headers: List<String>,
    ageCells: List<BaziCell>,
    ordered: List<DetailColumn>,
    dayStem: HeavenStem,
    dayPos: Int,
    isMale: Boolean
) {
    // 干支关系连线：对当前列顺序的所有两两组合计算（含胎命身/流运），与表格列对齐
    val relDark = Appearance.isDark(this)
    val relDensity = resources.displayMetrics.density
    val allLinks = GanZhiRelation.linksFor(columns.map { it.name }, allPairs = true)
    // 主表格只画「聚焦列」相关的连线：默认聚焦日主，点某柱后切换聚焦（不做满屏两两）
    val focusCol = if (relationFocusCol in columns.indices) relationFocusCol else dayPos
    fun focusLinks(links: List<GanZhiRelation.Link>) =
        links.filter { it.from == focusCol || it.to == focusCol }
    val linkResult = GanZhiRelation.LinkResult(
        focusLinks(allLinks.stemLinks), focusLinks(allLinks.branchLinks)
    )
    fun relDrawable(links: List<GanZhiRelation.Link>, top: Boolean) =
        RelationDrawable(columns.size, 40.dp(), links, relDensity, above = top, dark = relDark)

    addRow(table, "日期", headers.map { BaziCell(it, 10f, baziInk3()) })

    // 岁年：每列的年龄/年份格已随列一起重排，顺序与日期/干支各行完全一致
    addRow(table, "岁年", ageCells)

    val masterIdx = masterColumnIndex(columns, dayPos)
    val detailTenStars = columns.mapIndexed { index, pillar ->
        if (index == masterIdx) (if (isMale) "元男" else "元女")
        else dayStem.getTenStar(pillar.heavenStem).name
    }
    if (PaipanPrefs.major(this, "main")) {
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
    }

    // 点击干支切换连线聚焦列（太极点选取模式下仍走选太极点）
    val focusClick: (Int) -> Unit = { index ->
        if (!taijiPicking) {
            relationFocusCol = if (relationFocusCol == index) -1 else index
            buildDetailTable()
        }
    }
    addRow(
        table, "天干",
        columns.mapIndexed { index, pillar ->
            BaziCell(
                pillar.heavenStem.name,
                if (ordered[index].isNatal) 21f else 19f,
                elementColor(pillar.heavenStem.element.name),
                true,
                mark = !isDayMaster && pillar.heavenStem.name == dayStem.name,
                focus = !taijiPicking && index == focusCol
            )
        },
        onCellClick = if (taijiPicking) {
            { index -> pickStem(columns[index].heavenStem) }
        } else focusClick,
        relationDrawable = relDrawable(linkResult.stemLinks, top = true)
    )

    addRow(
        table, "地支",
        columns.mapIndexed { index, pillar ->
            BaziCell(
                pillar.earthBranch.name,
                if (ordered[index].isNatal) 21f else 19f,
                elementColor(pillar.earthBranch.element.name),
                true,
                focus = !taijiPicking && index == focusCol
            )
        },
        onCellClick = if (taijiPicking) null else focusClick,
        relationDrawable = relDrawable(linkResult.branchLinks, top = false)
    )

    addHiddenRow(table, columns, dayStem, taijiPicking)
}

/** 细盘属性行与神煞：星运/自坐/空亡/纳音/旺衰、神煞、关系图入口、流年提示 */
private fun BaziActivity.addDetailAttributeRows(
    table: LinearLayout,
    columns: List<SixtyCycle>,
    headers: List<String>,
    ordered: List<DetailColumn>,
    extras: List<SixtyCycle>,
    dayStem: HeavenStem
) {
    if (PaipanPrefs.major(this, "trend")) {
        addRow(
            table, "星运",
            columns.map { BaziCell(dayStem.getTerrain(it.earthBranch).name, 11f, baziInk()) }
        )
    }
    if (PaipanPrefs.major(this, "self_seat")) {
        addRow(
            table, "自坐",
            columns.map {
                BaziCell(it.heavenStem.getTerrain(it.earthBranch).name, 11f, baziInk())
            }
        )
    }
    if (PaipanPrefs.major(this, "pillar_voids")) {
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
    }
    if (PaipanPrefs.major(this, "melodic_element")) {
        addRow(
            table, "纳音",
            columns.map { BaziCell(soundColoredText(it.sound.name), 9.5f, baziInk()) }
        )
    }
    // 「旺相休囚死」：四柱与流运各列按地支五行在月令下标注旺衰，受同一开关控制
    if (PaipanPrefs.major(this, "prosperity_decline")) {
        val monthElement = eightChar.month.earthBranch.element.name
        addRow(
            table, "旺衰",
            columns.map { pillar ->
                val el = pillar.earthBranch.element.name
                BaziCell("$el${prosperityStateOf(el, monthElement)}", 10f, elementColor(el))
            }
        )
    }

    val shenSha = ShenSha.calculateWith(eightChar, extras, gender == Gender.MAN)
    // 神煞结果按源索引取回，再按重排后的列顺序写入，保证与干支列对齐
    detailShenShaData = ordered.map { col -> shenSha.getOrElse(col.srcIndex) { emptyList() } }
    if (PaipanPrefs.major(this, "gods")) {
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
    }

    // 神煞下方入口：点击进入独立「干支关系图」页面（线用主表同一套 RelationDrawable）
    buildRelationGraphEntry(table, columns.map { it.name }, headers)
    buildFortuneHint()
}
