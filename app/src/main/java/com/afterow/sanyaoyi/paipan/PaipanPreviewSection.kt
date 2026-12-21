package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.BaziUiRenderer
import com.afterow.sanyaoyi.prosperityStateOf
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.utils.RenYuanCommander
import com.afterow.sanyaoyi.utils.ShenSha
import com.google.android.material.switchmaterial.SwitchMaterial
import com.tyme.eightchar.ChildLimit
import com.tyme.enums.Gender
import com.tyme.solar.SolarTime
import com.tyme.sixtycycle.EarthBranch
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle

/**
 * 排盘配置面板的「预览」部分：运程卡格子、旺衰、基本页签的命盘小样。
 *
 * 从 PaipanSheetController 抽出的视图装配逻辑，以扩展函数形式承载；
 * 面板主体只保留页签、内容分发与选项交互。
 */


    /** 预览表格里已经用行内开关控制的字段（这些不再出现在下方运程卡开关组） */
    private val PREVIEW_FIELD_KEYS = setOf(
        "main", "trend", "self_seat", "pillar_voids", "melodic_element", "gods"
    )

    /** 运程卡预览里用行内开关控制的字段 */
    private val FORTUNE_ROW_KEYS = setOf(
        "scroll_dayun", "scroll_year", "scroll_month", "scroll_day", "scroll_time"
    )

    // ============================================================
    // 细盘 · 运程卡格子预览（大运/流年/流月/流日/流时）
    // 数据用示例盘 1945-09-09 09:30 男，tyme4j 现成 API 推导，
    // 干支走本地 ElementColors 着色；每行开关与真页细盘同一份偏好。
    // ============================================================

internal data class FortuneCell(
        val top: String,
        val stem: String,
        val branch: String,
        val stemStar: String,
        val branchStar: String,
        val stemElement: String,
        val branchElement: String,
    )

internal data class FortuneRow(
        val key: String,
        val label: String,
        val cells: List<FortuneCell>,
    )

    /** 十神缩写 */
internal fun PaipanSheetController.shortStar(name: String): String = when (name) {
        "比肩" -> "比"; "劫财" -> "劫"
        "食神" -> "食"; "伤官" -> "伤"
        "正财" -> "财"; "偏财" -> "才"
        "正官" -> "官"; "七杀" -> "杀"
        "正印" -> "印"; "枭神" -> "枭"; "偏印" -> "枭"
        else -> name
    }

internal fun PaipanSheetController.branchStar(branch: EarthBranch, dayStem: HeavenStem): String =
        branch.hideHeavenStems.firstOrNull()?.let {
            shortStar(dayStem.getTenStar(it.heavenStem).name)
        } ?: ""

internal fun PaipanSheetController.cellOf(
        top: String, sixty: SixtyCycle, dayStem: HeavenStem,
    ): FortuneCell = FortuneCell(
        top = top,
        stem = sixty.heavenStem.name,
        branch = sixty.earthBranch.name,
        stemStar = shortStar(dayStem.getTenStar(sixty.heavenStem).name),
        branchStar = branchStar(sixty.earthBranch, dayStem),
        stemElement = sixty.heavenStem.element.name,
        branchElement = sixty.earthBranch.element.name,
    )

    /** 示例盘生成五行运程行；每行取 6 格横向预览。 */
internal fun PaipanSheetController.buildFortuneRows(): List<FortuneRow> {
        val solarTime = SolarTime.fromYmdHms(1945, 9, 9, 9, 30, 0)
        val eightChar = solarTime.lunarHour.eightChar
        val dayStem = eightChar.day.heavenStem
        val birthYear = solarTime.solarDay.year

        val childLimit = ChildLimit.fromSolarTime(solarTime, Gender.MAN)
        val startDecade = childLimit.startDecadeFortune
        val decades = generateSequence(startDecade) { it.next(1) }.take(10).toList()

        // 大运：小运（起运前合并 1 格）+ 前 5 步
        val decadeCells = mutableListOf<FortuneCell>()
        val startAge = childLimit.startAge
        if (startAge > 1) {
            decadeCells += cellOf("小运\n1~${startAge - 1}岁", eightChar.hour, dayStem)
        }
        decades.take(5).forEach { d ->
            decadeCells += cellOf("${d.startAge}岁\n${d.startSixtyCycleYear.year}", d.sixtyCycle, dayStem)
        }

        // 流年：起运年起 6 年
        val firstYear = startDecade.startSixtyCycleYear.year
        val yearCells = (firstYear until firstYear + 6).map { y ->
            cellOf("$y\n${y - birthYear + 1}岁",
                com.tyme.sixtycycle.SixtyCycleYear.fromYear(y).sixtyCycle, dayStem)
        }

        // 流月：起运后第 3 个流年的前 6 个节气月
        val flowYear = com.tyme.sixtycycle.SixtyCycleYear.fromYear(firstYear + 2)
        val termNames = listOf("立春", "惊蛰", "清明", "立夏", "芒种", "小暑",
            "立秋", "白露", "寒露", "立冬", "大雪", "小寒")
        val monthCells = flowYear.months.take(6).mapIndexed { idx, month ->
            val d = month.days.firstOrNull()?.solarDay
            val top = termNames.getOrElse(idx) { "" } + "\n" + (d?.let { "${it.month}/${it.day}" } ?: "")
            cellOf(top, month.sixtyCycle, dayStem)
        }

        // 流日：第一个流月的前 6 天
        val flowMonth = flowYear.months.firstOrNull()
        val dayCells = (flowMonth?.days ?: emptyList()).take(6).map { day ->
            val d = day.solarDay
            cellOf("${d.month}/${d.day}\n日", day.sixtyCycle, dayStem)
        }

        // 流时：第一个流日的前 6 个时辰
        val flowDay = flowMonth?.days?.firstOrNull()
        val hourCells = (flowDay?.hours ?: emptyList()).take(6).map { hour ->
            val h = hour.sixtyCycle
            cellOf("${h.earthBranch.name}时", h, dayStem)
        }

        return listOf(
            FortuneRow("scroll_dayun", "大运", decadeCells),
            FortuneRow("scroll_year", "流年", yearCells),
            FortuneRow("scroll_month", "流月", monthCells),
            FortuneRow("scroll_day", "流日", dayCells),
            FortuneRow("scroll_time", "流时", hourCells),
        )
    }

    /** 运程卡预览卡片：标题 + 五行横排格子 + 每行开关（关闭置灰保留） */
internal fun PaipanSheetController.buildFortunePreview(parent: LinearLayout) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        card.addView(TextView(context).apply {
            text = "运程卡"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        card.addView(TextView(context).apply {
            text = "关闭仅置灰预览，真页对应行同步隐藏"
            textSize = 11.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        })

        val ui = BaziUiRenderer(context)
        buildFortuneRows().forEach { row ->
            val enabled = PaipanPrefs.major(context, row.key)
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(7), 0, dp(7))
                alpha = if (enabled) 1f else 0.4f
            }
            line.addView(TextView(context).apply {
                text = row.label
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.cfg_ink_2))
                layoutParams = LinearLayout.LayoutParams(dp(40), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            val hsv = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    row.cells.forEach { c ->
                        addView(buildFortuneCell(ui, c), LinearLayout.LayoutParams(
                            dp(46), LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(4) })
                    }
                })
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            line.addView(hsv)
            line.addView(SwitchMaterial(context).apply {
                isChecked = enabled
                styleSwitch(this)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    PaipanPrefs.setMajor(context, row.key, checked)
                    onSaved(row.key)
                    renderContent()
                }
            }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6)
            })
            card.addView(line)
        }
        parent.addView(card)
    }

    /** 单个运程格子：顶部小字 / 干(五行色)+十神 / 支(五行色)+十神 */
internal fun PaipanSheetController.buildFortuneCell(ui: BaziUiRenderer, c: FortuneCell): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_option)
            setPadding(dp(2), dp(5), dp(2), dp(5))
            addView(TextView(context).apply {
                text = c.top
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(AppColors.c(R.color.cfg_ink_3))
                maxLines = 2
            })
            addView(TextView(context).apply {
                text = spanStar(c.stem, c.stemStar, ui.elementColor(c.stemElement))
                textSize = 15f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = spanStar(c.branch, c.branchStar, ui.elementColor(c.branchElement))
                textSize = 15f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
            })
        }

    /** 干支大字（五行色）+ 右侧小号十神 */
internal fun PaipanSheetController.spanStar(ganZhi: String, star: String, color: Int): CharSequence =
        SpannableStringBuilder().apply {
            append(ganZhi)
            setSpan(ForegroundColorSpan(color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (star.isNotEmpty()) {
                val s = length
                append(" $star")
                setSpan(ForegroundColorSpan(AppColors.c(R.color.cfg_ink_3)), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(android.text.style.RelativeSizeSpan(0.62f), s, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

    /** 旺相休囚死预览：五行旺衰文字 + 开关 */
internal fun PaipanSheetController.buildProsperityPreview(parent: LinearLayout) {
        val enabled = PaipanPrefs.major(context, "prosperity_decline")
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(15), dp(12), dp(15), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            text = "旺相休囚死"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        textCol.addView(TextView(context).apply {
            text = "当令者旺，我生者相，生我者休，克我者囚，我克者死"
            textSize = 11f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
        })
        val ui = BaziUiRenderer(context)
        val eightChar = SolarTime.fromYmdHms(1945, 9, 9, 9, 30, 0).lunarHour.eightChar
        val monthElement = eightChar.month.earthBranch.element.name
        val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
        val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")
        val wang = SpannableStringBuilder()
        listOf("木", "火", "土", "金", "水").forEachIndexed { idx, el ->
            if (idx > 0) wang.append("  ")
            val state = when {
                el == monthElement -> "旺"
                generates[monthElement] == el -> "相"
                generates[el] == monthElement -> "休"
                controls[el] == monthElement -> "囚"
                else -> "死"
            }
            val s = wang.length
            wang.append("$el$state")
            wang.setSpan(ForegroundColorSpan(ui.elementColor(el)), s, wang.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        textCol.addView(TextView(context).apply {
            text = wang
            textSize = 13f
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        })
        row.addView(textCol)
        row.addView(SwitchMaterial(context).apply {
            isChecked = enabled
            styleSwitch(this)
            setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                PaipanPrefs.setMajor(context, "prosperity_decline", checked)
                onSaved("prosperity_decline")
                renderContent()
            }
        }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT))
        row.alpha = if (enabled) 1f else 0.4f
        card.addView(row)
        parent.addView(card)
    }

    // ---------------- 基本页签：真实命盘预览表格（复用 BaziUiRenderer 本地渲染） ----------------
internal data class PreviewLine(
        val label: String,
        val key: String?,          // null = 该行无开关（天干/地支为固定核心列）
        val cells: List<CharSequence>,
    )

    /**
     * 命盘预览：直接用项目现成的八字数据与渲染器绘制，不手写色值、不放 emoji。
     * 示例盘取 1945-09-09 09:30 = 乙酉 乙酉 辛巳 癸巳（与官方配置示例一致）。
     * 各行的五行色来自 [BaziUiRenderer.elementColor] → 本地 ElementColors，
     * 藏干/空亡/纳音/神煞同样复用渲染器现成方法。
     */
internal fun PaipanSheetController.buildChartPreview(parent: LinearLayout, major: Boolean) {
        parent.addView(TextView(context).apply {
            text = if (major) "预览效果 · 开关控制专业细盘显示项"
                   else "预览效果 · 开关控制基本命盘显示项"
            textSize = 11.5f
            setTypeface(typeface, Typeface.NORMAL)
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            setBackgroundResource(R.drawable.bg_chip_group)
            setPadding(dp(14), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        val ui = BaziUiRenderer(context)
        val eightChar = SolarTime.fromYmdHms(1945, 9, 9, 9, 30, 0).lunarHour.eightChar
        val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
        val dayStem = eightChar.day.heavenStem
        val headers = listOf("年柱", "月柱", "日柱", "时柱")

        // 干/支单字按五行着色（字号大），颜色来自本地 ElementColors
        fun stemCell(p: SixtyCycle): CharSequence = SpannableString(p.heavenStem.name).apply {
            setSpan(
                ForegroundColorSpan(ui.elementColor(p.heavenStem.element.name)),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        fun branchCell(p: SixtyCycle): CharSequence = SpannableString(p.earthBranch.name).apply {
            setSpan(
                ForegroundColorSpan(ui.elementColor(p.earthBranch.element.name)),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // 藏干：干 + 五行字（如 辛金 / 丙火庚金戊土），逐字按五行着色
        fun hiddenCell(p: SixtyCycle): CharSequence = SpannableStringBuilder().apply {
            p.earthBranch.hideHeavenStems.forEachIndexed { idx, hidden ->
                if (idx > 0) append("\n")
                val start = length
                val h = hidden.heavenStem
                append(h.name).append(h.element.name)
                setSpan(
                    ForegroundColorSpan(ui.elementColor(h.element.name)),
                    start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        // 副星：藏干对应的十神（如 比肩 / 正官劫财正印）
        fun assistCell(p: SixtyCycle): CharSequence =
            p.earthBranch.hideHeavenStems.joinToString("\n") { hidden ->
                dayStem.getTenStar(hidden.heavenStem).name
            }

        val shenSha = ShenSha.calculate(eightChar, true)
        val lines = listOf(
            PreviewLine("主星", "main", pillars.mapIndexed { i, p ->
                if (i == 2) "元男" else dayStem.getTenStar(p.heavenStem).name
            }),
            PreviewLine("天干", null, pillars.map { stemCell(it) }),
            PreviewLine("地支", null, pillars.map { branchCell(it) }),
            PreviewLine("藏干", "bottom_hide", pillars.map { hiddenCell(it) }),
            PreviewLine("副星", "assist", pillars.map { assistCell(it) }),
            PreviewLine("星运", "trend", pillars.map { dayStem.getTerrain(it.earthBranch).name }),
            PreviewLine("自坐", "self_seat", pillars.map { it.heavenStem.getTerrain(it.earthBranch).name }),
            PreviewLine("空亡", "pillar_voids", pillars.map {
                ui.branchColoredText(it.extraEarthBranches.map { b -> b.name })
            }),
            PreviewLine("纳音", "melodic_element", pillars.map { ui.soundColoredText(it.sound.name) }),
            // 「旺相休囚死」：每柱地支五行在月令下的旺衰，与真盘同一算法与偏好
            PreviewLine("旺衰", "prosperity_decline", pillars.map {
                val el = it.earthBranch.element.name
                val state = prosperityStateOf(el, eightChar.month.earthBranch.element.name)
                SpannableString("$el$state").apply {
                    setSpan(
                        ForegroundColorSpan(ui.elementColor(el)),
                        0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }),
            PreviewLine("神煞", "gods", pillars.indices.map { i ->
                ui.shenShaText(shenSha.getOrElse(i) { emptyList() })
            }),
        )

        val table = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(4), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        table.addView(buildPreviewRow("日期", headers, null, -1, major, enabled = true))
        lines.forEachIndexed { i, line ->
            // 细盘里藏干(bottom_hide)/副星(assist)是核心列，无独立开关，始终显示
            val alwaysOn = major && (line.key == "bottom_hide" || line.key == "assist")
            val enabled = line.key == null || alwaysOn || rowEnabled(context, line.key, major)
            // 关闭不再把整行移除，而是保留整行、内容置灰，对齐官方配置面板截图
            table.addView(buildPreviewRow(line.label, line.cells, line.key, i, major, enabled))
        }
        parent.addView(table)
    }

    /** 行开关读取：细盘走 major()，基本走 basic()；旺衰归细盘字段，两页都读 major() */
internal fun PaipanSheetController.rowEnabled(ctx: Context, key: String, major: Boolean): Boolean =
        if (key == "prosperity_decline") PaipanPrefs.major(ctx, key)
        else if (major) PaipanPrefs.major(ctx, key) else PaipanPrefs.basic(ctx, key)

internal fun PaipanSheetController.buildPreviewRow(
        label: String, values: List<CharSequence>, key: String?, rowIndex: Int, major: Boolean,
        enabled: Boolean = true,
    ): View {
        val multiline = values.any { it.contains('\n') }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(7), dp(6), dp(7))
            if (rowIndex >= 0 && rowIndex % 2 == 0) setBackgroundResource(R.drawable.bg_row_alt)
        }
        // 关闭开关：整行内容置灰（alpha 降为 0.4），但保留占位，不做直接消失。
        // 注意五行色是 Spannable 前景色，用 alpha 才能整体变淡而不破坏着色。
        val contentAlpha = if (enabled) 1f else 0.4f
        row.addView(TextView(context).apply {
            text = label
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            alpha = contentAlpha
            layoutParams = LinearLayout.LayoutParams(dp(46), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        // 字号分级对齐真八字页 BaziTableBuilder：干支大字 21f，十神/星运等小字 10.5~11f。
        // 之前主星等行误用 19f，导致字偏大。
        val cellSize = when {
            label == "日期" -> 10f
            label == "天干" || label == "地支" -> 21f
            multiline -> 11.5f
            else -> 10.5f // 主星 / 星运 / 自坐 / 空亡 / 纳音
        }
        values.forEach { v ->
            row.addView(TextView(context).apply {
                text = v
                textSize = cellSize
                setTypeface(typeface, if (label == "天干" || label == "地支") Typeface.BOLD else Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(AppColors.c(R.color.cfg_ink))
                setLineSpacing(0f, 1.15f)
                alpha = contentAlpha
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        if (key != null && !(major && (key == "bottom_hide" || key == "assist"))) {
            row.addView(SwitchMaterial(context).apply {
                isChecked = enabled
                styleSwitch(this)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    if (major) PaipanPrefs.setMajor(context, key, checked)
                    else PaipanPrefs.setBasic(context, key, checked)
                    onSaved(key)
                    renderContent()
                }
            }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            row.addView(View(context), LinearLayout.LayoutParams(dp(44), 1))
        }
        return row
    }
