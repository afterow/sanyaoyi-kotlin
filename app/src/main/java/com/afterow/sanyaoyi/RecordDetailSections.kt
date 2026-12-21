package com.afterow.sanyaoyi

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.HexagramCatalog
import com.afterow.sanyaoyi.utils.YaoFlip
import com.tyme.solar.SolarTime

/**
 * 卦例详情页的两块渲染：顶部时间/四柱信息条，以及主互变错综五列卦象。
 *
 * 从 [RecordDetailActivity] 外提。这两块只读状态、只往 binding 里填内容，
 * 与保存、验证、删除这些编辑流程无关，拆开后详情页主体只剩流程控制。
 */

    internal fun RecordDetailActivity.renderHeader() {
        binding.recordDate.text = chartTime.format(formatter)

        val solarTime = SolarTime.fromYmdHms(
            chartTime.year, chartTime.monthValue, chartTime.dayOfMonth,
            chartTime.hour, chartTime.minute, chartTime.second
        )
        binding.metaText.text = "${RecordSource.label(source)} · ${solarTime.lunarHour}"

        val baziRow = binding.baziRow
        baziRow.removeAllViews()
        val eightChar = solarTime.lunarHour.eightChar
        val pillars = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
        val labels = listOf("年柱", "月柱", "日柱", "时柱")
        pillars.forEachIndexed { index, pillar ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(this).apply {
                text = labels[index]
                textSize = 10f
                setTextColor(AppColors.c(R.color.c_aaaaaa))
                gravity = Gravity.CENTER
            })
            column.addView(TextView(this).apply {
                text = pillar.heavenStem.name
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.heavenStem.element.name))
                gravity = Gravity.CENTER
            })
            column.addView(TextView(this).apply {
                text = pillar.earthBranch.name
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.earthBranch.element.name))
                gravity = Gravity.CENTER
            })
            baziRow.addView(column)
        }
    }

internal data class RecordGuaColumn(
        val label: String,
        val name: String,
        val nature: String,
        val bits: List<Int>,
        val color: Int
    )

    /** 三爻卦：主、互、变、错、综五列 */
    internal fun RecordDetailActivity.renderGua(chart: List<String>) {
        if (chart.size < GuaCalculator.RESULT_SIZE) return
        val manName = chart[GuaCalculator.INDEX_MAN_GUA]
        val bianName = chart[GuaCalculator.INDEX_BIAN_GUA]
        val huName = chart[GuaCalculator.INDEX_HU_BEN]
        val man = HexagramCatalog.trigramByName(manName) ?: return
        val manBits = man.bits

        val hu = HexagramCatalog.trigramByName(huName)
        val bian = HexagramCatalog.trigramByName(bianName)
        val cuo = HexagramCatalog.trigramOf(YaoFlip.cuo(manBits))
        val zong = HexagramCatalog.trigramOf(manBits.reversed())

        val columns = listOf(
            RecordGuaColumn("[主]", man.name, man.nature, manBits, AppColors.c(R.color.c_8d6e2f)),
            RecordGuaColumn("[互]", hu?.name ?: "", hu?.nature ?: "", hu?.bits ?: emptyList(), AppColors.c(R.color.c_c62828)),
            RecordGuaColumn("[变]", bian?.name ?: "", bian?.nature ?: "", bian?.bits ?: emptyList(), AppColors.c(R.color.c_c08a00)),
            RecordGuaColumn("[错]", cuo?.name ?: "", cuo?.nature ?: "", cuo?.bits ?: emptyList(), AppColors.c(R.color.c_2e7d32)),
            RecordGuaColumn("[综]", zong?.name ?: "", zong?.nature ?: "", zong?.bits ?: emptyList(), AppColors.c(R.color.c_d4b106))
        )

        val row = binding.guaRow
        row.removeAllViews()
        columns.forEachIndexed { index, columnData ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(this).apply {
                text = columnData.label
                textSize = 12f
                setTextColor(AppColors.c(R.color.c_8a8a8a))
                gravity = Gravity.CENTER
            })

            val linesBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(dp(46), LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(14) }
            }
            for (lineIndex in 2 downTo 0) {
                val isYang = columnData.bits.getOrNull(lineIndex) == 1
                val lineRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(9)
                    ).apply { bottomMargin = dp(9) }
                }
                if (isYang) {
                    lineRow.addView(bar(columnData.color))
                } else {
                    lineRow.addView(bar(columnData.color))
                    lineRow.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(9), dp(1))
                    })
                    lineRow.addView(bar(columnData.color))
                }
                if (index == 0 && lineIndex in changing) {
                    lineRow.addView(TextView(this).apply {
                        text = "○"
                        textSize = 9f
                        setTextColor(columnData.color)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(dp(11), dp(11))
                    })
                }
                linesBox.addView(lineRow)
            }
            column.addView(linesBox)
            column.addView(TextView(this).apply {
                text = columnData.name
                textSize = 16f
                setTextColor(AppColors.c(R.color.c_1a1a1a))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })
            column.addView(TextView(this).apply {
                text = columnData.nature
                textSize = 11f
                setTextColor(AppColors.c(R.color.c_9a9a9a))
                gravity = Gravity.CENTER
            })
            row.addView(column)
        }
    }

    internal fun RecordDetailActivity.bar(color: Int): View = View(this).apply {
        setBackgroundColor(color)
        layoutParams = LinearLayout.LayoutParams(0, dp(7), 1f)
    }

    private fun RecordDetailActivity.dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
