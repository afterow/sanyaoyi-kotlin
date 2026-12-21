package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.BaziUiRenderer
import com.afterow.sanyaoyi.prosperityStateOf
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.ShenSha
import com.tyme.sixtycycle.SixtyCycle
import com.google.android.material.switchmaterial.SwitchMaterial
import com.tyme.solar.SolarTime

/**
 * 排盘预览的「主盘表格」：四柱+藏干+十神的表格网格逐行装配。
 *
 * 从 [PaipanPreviewSection] 拆出。它与运程、旺衰那两块互不依赖，只是把同一份排盘数据
 * 铺成可横向滚动的表。
 */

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
            tag = key?.let { previewAlphaTag(it, major) }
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
                tag = key?.let { previewAlphaTag(it, major) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        if (key != null && !(major && (key == "bottom_hide" || key == "assist"))) {
            row.addView(SwitchMaterial(context).apply {
                isChecked = enabled
                styleSwitch(this)
                tag = previewSwitchTag(key, major)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    if (major) PaipanPrefs.setMajor(context, key, checked)
                    else PaipanPrefs.setBasic(context, key, checked)
                    onSaved(key)
                    // 开关只改变置灰，不再整块重建预览
                    refreshPreviewStates()
                }
            }, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            row.addView(View(context), LinearLayout.LayoutParams(dp(44), 1))
        }
        return row
    }
