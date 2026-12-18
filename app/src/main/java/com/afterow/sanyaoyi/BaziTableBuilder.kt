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
internal fun prosperityStateOf(element: String, monthElement: String): String {
    val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
    val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")
    return when {
        element == monthElement -> "旺"
        generates[monthElement] == element -> "相"
        generates[element] == monthElement -> "休"
        controls[element] == monthElement -> "囚"
        else -> "死"
    }
}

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
    // 「四柱切换」配置：默认年月日时，可切为时日月年（专业细盘读取同一偏好）。
    val natalTimeFirst = PaipanPrefs.natalOrder(this) == PaipanPrefs.NATAL_TIME_FIRST
    val naturalPillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
    val pillars = if (natalTimeFirst) naturalPillars.asReversed() else naturalPillars
    val pillarHeaders = listOf("年柱", "月柱", "日柱", "时柱").let {
        if (natalTimeFirst) it.asReversed() else it
    }
    // 胎命身：问真把 身宫、命宫、胎元 排在四柱左侧
    val fetalPillars = if (fetalBodyMode) {
        listOf(eightChar.bodySign, eightChar.ownSign, eightChar.fetalOrigin)
    } else emptyList()
    val columns = fetalPillars + pillars
    val fetalCount = fetalPillars.size
    val dayIdx = fetalCount + if (natalTimeFirst) 1 else 2
    val headers = listOf("身宫", "命宫", "胎元").take(fetalCount) + pillarHeaders
    val dayStem = baseStem
    val isMale = gender == Gender.MAN
    val stemSize = if (columns.size > 5) 19f else 21f
    val pick = taijiPicking

    // 干支关系连线：按当前列顺序（含胎命身/倒序）计算，列索引与表格对齐
    val linkResult = GanZhiRelation.linksFor(columns.map { it.name })
    val relDark = Appearance.isDark(this)
    val relDensity = resources.displayMetrics.density
    fun relDrawable(links: List<GanZhiRelation.Link>, top: Boolean) =
        RelationDrawable(columns.size, 40.dp(), links, relDensity, above = top, dark = relDark)

    // ---- 四柱主体行：日期 / 十神 / 天干 / 地支 ----
    addBasicPillarRows(table, columns, headers, dayStem, dayIdx, isMale, stemSize, pick,
        linkResult, ::relDrawable)

    // ---- 属性行：藏干 / 星运 / 自坐 / 空亡 / 纳音 / 旺衰 ----
    addBasicAttributeRows(table, columns, dayStem, pick)

    // ---- 神煞与汇总行：神煞 / 十神统计 / 吉凶 / 原局干支关系 ----
    addBasicShenShaRows(table, columns, pillars, fetalCount, natalTimeFirst)
}

/** 基本盘四柱主体行：日期、十神、天干、地支（含干支关系连线与点击） */
private fun BaziActivity.addBasicPillarRows(
    table: LinearLayout,
    columns: List<SixtyCycle>,
    headers: List<String>,
    dayStem: HeavenStem,
    dayIdx: Int,
    isMale: Boolean,
    stemSize: Float,
    pick: Boolean,
    linkResult: GanZhiRelation.LinkResult,
    relDrawable: (List<GanZhiRelation.Link>, Boolean) -> RelationDrawable
) {
    addRow(table, "日期", headers.map { BaziCell(it, 10f, baziInk3()) })
    val masterIdx = masterColumnIndex(columns, dayIdx)
    val tenStars = columns.mapIndexed { index, pillar ->
        if (index == masterIdx) (if (isMale) "元男" else "元女")
        else dayStem.getTenStar(pillar.heavenStem).name
    }
    // 「主星」开关控制十神行
    if (PaipanPrefs.basic(this, "main")) {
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
    }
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
        } else null,
        relationDrawable = relDrawable(linkResult.stemLinks, true)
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
        },
        relationDrawable = relDrawable(linkResult.branchLinks, false)
    )
}

/** 基本盘属性行：藏干、星运、自坐、空亡、纳音、旺衰 */
private fun BaziActivity.addBasicAttributeRows(
    table: LinearLayout,
    columns: List<SixtyCycle>,
    dayStem: HeavenStem,
    pick: Boolean
) {
    if (PaipanPrefs.basic(this, "bottom_hide")) {
        addHiddenRow(table, columns, dayStem, pick)
    }
    if (PaipanPrefs.basic(this, "trend")) {
        addRow(
            table, "星运",
            columns.map { BaziCell(dayStem.getTerrain(it.earthBranch).name, 11f, baziInk()) }
        )
    }
    if (PaipanPrefs.basic(this, "self_seat")) {
        addRow(
            table, "自坐",
            columns.map {
                BaziCell(it.heavenStem.getTerrain(it.earthBranch).name, 11f, baziInk())
            }
        )
    }
    if (PaipanPrefs.basic(this, "pillar_voids")) {
        addRow(
            table, "空亡",
            columns.map { BaziCell(branchColoredText(it.extraEarthBranches.map { b -> b.name }), 10f, baziInk()) }
        )
    }
    if (PaipanPrefs.basic(this, "melodic_element")) {
        addRow(
            table, "纳音",
            columns.map { BaziCell(soundColoredText(it.sound.name), 9.5f, baziInk()) }
        )
    }
    // 「旺相休囚死」：每柱地支五行在月令下的旺衰状态，受排盘配置开关控制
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
}

/** 基本盘神煞与汇总行：神煞、十神统计、吉凶、原局干支关系 */
private fun BaziActivity.addBasicShenShaRows(
    table: LinearLayout,
    columns: List<SixtyCycle>,
    pillars: List<SixtyCycle>,
    fetalCount: Int,
    natalTimeFirst: Boolean
) {
    val shenShaBase = if (fetalCount == 0) {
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
    // 神煞按原始四柱顺序计算；若切换为「时日月年」，仅反转四柱段，胎命身仍留在左侧。
    val shenSha = if (natalTimeFirst) {
        shenShaBase.take(fetalCount) + shenShaBase.drop(fetalCount).asReversed()
    } else shenShaBase
    shenShaColumns = shenSha
    if (PaipanPrefs.basic(this, "gods")) {
        addRow(
            table, "神煞",
            columns.indices.map { index ->
                BaziCell(
                    shenShaText(shenSha.getOrElse(index) { emptyList() }),
                    8f,
                    baziGold(),
                    verticalTop = true
                )
            },
            onCellClick = null,
            labelWidthDp = if (fetalCount > 0) 34 else 40,
            linked = true
        )
    }
    addWideRow(table, "十神", tenStarSummary())
    val allShenSha = shenSha.flatten()
    val ji = allShenSha.count { ShenSha.kindOf(it) == "吉神" }
    val xiong = allShenSha.count { ShenSha.kindOf(it) == "凶煞" }
    val other = allShenSha.size - ji - xiong
    addWideRow(table, "吉凶", "吉神 $ji · 凶煞 $xiong · 其他 $other")

    // 原局干支关系（问真基本排盘在神煞之后的三行）：天干、地支、整柱
    if (PaipanPrefs.basic(this, "relation_chart")) {
        val relation = GanZhiRelation.calculate(pillars.map { it.name })
        addWideRow(table, "原局天干", relation.stems.joinToString("、"))
        addWideRow(table, "原局地支", relation.branches.joinToString("、"))
        addWideRow(table, "原局整柱", relation.pillars.joinToString("、"))
    }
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

