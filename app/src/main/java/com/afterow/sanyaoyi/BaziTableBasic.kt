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

/** 八字表格构建（四柱 + 属性 + 神煞，即「基本信息」表）。 */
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
