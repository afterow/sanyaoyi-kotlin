package com.afterow.sanyaoyi

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.utils.ElementColors
import com.tyme.solar.SolarTime
import java.time.LocalDateTime

/**
 * 卦例列表的单行卡片：序号线、时间、四柱与摘要条目。
 *
 * 从 [CaseActivity] 拆出。行卡片只读一条记录的字段，与分页、搜索、筛选无关。
 */

    internal fun CaseActivity.buildRow(no: Int, time: LocalDateTime, entries: List<Pair<String, String>>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16.dp(), 14.dp(), 14.dp(), 14.dp())
            setBackgroundResource(R.drawable.bg_book_item)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10.dp() }
            isClickable = true
        }

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(this).apply {
            text = "命盘$no"
            textSize = 17f
            setTextColor(getColor(R.color.bazi_ink))
            setTypeface(typeface, Typeface.BOLD)
        })
        titleRow.addView(TextView(this).apply {
            text = if (isMale()) "男" else "女"
            textSize = 12f
            setTextColor(getColor(R.color.bazi_ink3))
            setPadding(6.dp(), 0, 0, 0)
        })
        info.addView(titleRow)

        info.addView(TextView(this).apply {
            text = "阳历${time.year}年${time.monthValue}月${time.dayOfMonth}日 " +
                "%02d:%02d".format(time.hour, time.minute)
            textSize = 12.5f
            setTextColor(getColor(R.color.bazi_ink3))
            setPadding(0, 5.dp(), 0, 0)
        })

        info.addView(TextView(this).apply {
            text = "断事笔记 ${entries.size} 条"
            textSize = 11f
            setTextColor(AppColors.c(R.color.bazi_green))
            setPadding(0, 4.dp(), 0, 0)
        })
        row.addView(info)
        row.addView(buildPillars(time))
        row.addView(ImageView(this).apply {
            setBackgroundResource(R.drawable.bg_seal)
            layoutParams = LinearLayout.LayoutParams(38.dp(), 38.dp()).apply {
                marginStart = 10.dp()
            }
        })

        row.setOnClickListener { openChart(time) }
        row.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setMessage("删除这一盘的全部断事笔记？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除") { _, _ ->
                    NoteStore.write(NoteStore.prefs(this), time, emptyList())
                    renderNotes()
                }
                .show()
            true
        }
        return row
    }

    /** 右侧四柱：四列并排，天干一行、地支一行，按五行着色 */
    internal fun CaseActivity.buildPillars(time: LocalDateTime): View {
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val eight = runCatching {
            SolarTime.fromYmdHms(
                time.year, time.monthValue, time.dayOfMonth, time.hour, time.minute, 0
            ).lunarHour.eightChar
        }.getOrNull() ?: return grid

        listOf(eight.year, eight.month, eight.day, eight.hour).forEach { pillar ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = 9.dp() }
            }
            column.addView(TextView(this).apply {
                text = pillar.heavenStem.name
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.heavenStem.element.name, isDark()))
            })
            column.addView(TextView(this).apply {
                text = pillar.earthBranch.name
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.earthBranch.element.name, isDark()))
                setPadding(0, 2.dp(), 0, 0)
            })
            grid.addView(column)
        }
        return grid
    }
