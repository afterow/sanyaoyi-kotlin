package com.afterow.sanyaoyi.widgets

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.utils.PillarTimeResolver
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.abs

/**
 * 日期选择器的三套滚轮：公历、农历、四柱干支。
 *
 * 从 [DateTimePickerDialog] 外提。滚轮只负责「读当前值 → 生成列 → 回写选择」，
 * 视图外壳与确认流程留在对话框本体，文件因此从 440 行降到 280 行。
 */

    internal fun DateTimePickerDialog.renderWheels() {
        updateTabStyle()
        wheelsContainer.removeAllViews()
        pillarCapViews.fill(null)
        when (mode) {
            DateTimePickerDialog.Mode.SOLAR -> renderSolarWheels()
            DateTimePickerDialog.Mode.LUNAR -> renderLunarWheels()
            DateTimePickerDialog.Mode.PILLAR -> renderPillarWheels()
        }
        refreshPreview()
    }

    internal fun DateTimePickerDialog.addWheel(
        label: String, weight: Float, items: List<String>, selected: Int,
        slot: Int = -1, first: Boolean = false, loop: Boolean = false, onPick: (Int) -> Unit
    ): WheelView {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        }
        wrapper.addView(columnCap(label, slot, first, placeholder = slot == -1))
        // 标题下方横线贯通全部五列（分列用等高占位行保证齐平）
        wrapper.addView(View(context).apply {
            setBackgroundColor(AppColors.c(R.color.app_sep))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, maxOf(dp(1f), 1)
            ).apply { topMargin = dp(2f); bottomMargin = dp(6f) }
        })
        val w = WheelView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            this.loop = loop
            setItems(items, selected)
            onSelectedListener = { index, _ -> onPick(index) }
        }
        wrapper.addView(w)
        wheelsContainer.addView(wrapper)
        return w
    }

    internal fun DateTimePickerDialog.renderSolarWheels() {
        val years = (yearMin..yearMax).map { "$it" }
        val months = (1..12).map { fmt2(it) }
        addWheel("年", 1.2f, years, current.year - yearMin, slot = 0) { idx ->
            val y = yearMin + idx
            val d = minOf(current.dayOfMonth, YearMonth.of(y, current.monthValue).lengthOfMonth())
            current = current.withYear(y).withDayOfMonth(d)
            onDateChanged()
        }
        addWheel("月", 0.85f, months, current.monthValue - 1, slot = 1, loop = true) { idx ->
            val m = idx + 1
            val d = minOf(current.dayOfMonth, YearMonth.of(current.year, m).lengthOfMonth())
            current = current.withMonth(m).withDayOfMonth(d)
            onDateChanged()
        }
        addWheel("日", 0.85f, (1..31).map { fmt2(it) }, current.dayOfMonth - 1, slot = 2, loop = true) { idx ->
            val dim = YearMonth.of(current.year, current.monthValue).lengthOfMonth()
            current = current.withDayOfMonth(minOf(idx + 1, dim))
            onDateChanged()
        }
        addWheel("时", 0.85f, (0..23).map { fmt2(it) }, current.hour, slot = 3, loop = true) { idx ->
            current = current.withHour(idx); onDateChanged()
        }
        addWheel("分", 0.85f, (0..59).map { fmt2(it) }, current.minute, first = false, loop = true) { idx ->
            current = current.withMinute(idx); onDateChanged()
        }
    }

    internal fun DateTimePickerDialog.onDateChanged() = refreshPreview()

    internal fun DateTimePickerDialog.renderLunarWheels() {
        // 农历推算仅 1..9998 可靠；钳制年份后推算农历月/日
        val lh = SolarTime.fromYmdHms(
            safeEcYear(current.year), current.monthValue, current.dayOfMonth,
            current.hour, current.minute, 0
        ).lunarHour
        val lunarYear = lh.lunarDay.lunarMonth.lunarYear.year
        val lunarMonthObj = lh.lunarDay.lunarMonth
        val years = (yearMin..yearMax).map { "$it" }
        addWheel("年", 1.1f, years, lunarYear - yearMin, slot = 0) { idx ->
            applyLunar(safeEcYear(yearMin + idx), lunarMonthObj.monthWithLeap, lh.lunarDay.day)
        }
        val monthObjs = com.tyme.lunar.LunarYear.fromYear(lunarYear).months
        val monthLabels = monthObjs.map { m ->
            (if (m.month < 0) "闰" else "") + com.tyme.lunar.LunarMonth.NAMES[abs(m.month) - 1]
        }
        val curMonthIdx = monthObjs.indexOfFirst {
            it.monthWithLeap == lunarMonthObj.monthWithLeap
        }.coerceAtLeast(0)
        addWheel("月", 1f, monthLabels, curMonthIdx, slot = 1, loop = true) { idx ->
            val m = monthObjs[wrapIdx(idx, monthObjs.size)]
            applyLunar(lunarYear, m.monthWithLeap, minOf(lh.lunarDay.day, m.dayCount))
        }
        val dayLabels = (1..monthObjs[curMonthIdx].dayCount).map { com.tyme.lunar.LunarDay.NAMES[it - 1] }
        addWheel("日", 0.95f, dayLabels, (lh.lunarDay.day - 1).coerceIn(0, dayLabels.size - 1),
            slot = 2, loop = true) { idx ->
            applyLunar(lunarYear, lunarMonthObj.monthWithLeap, wrapIdx(idx, dayLabels.size) + 1)
        }
        addWheel("时", 0.85f, (0..23).map { fmt2(it) }, current.hour, slot = 3, loop = true) { idx ->
            current = current.withHour(idx); onDateChanged()
        }
        addWheel("分", 0.85f, (0..59).map { fmt2(it) }, current.minute, loop = true) { idx ->
            current = current.withMinute(idx); onDateChanged()
        }
    }

    /** 循环列回调下标可能来自负虚拟坐标，取模到合法范围 */
    internal fun DateTimePickerDialog.wrapIdx(idx: Int, size: Int): Int = ((idx % size) + size) % size

    internal fun DateTimePickerDialog.applyLunar(lunarYear: Int, monthWithLeap: Int, day: Int) {
        try {
            val ld = com.tyme.lunar.LunarDay.fromYmd(lunarYear, monthWithLeap, day)
            val sd = ld.solarDay
            current = LocalDateTime.of(sd.year, sd.month, sd.day, current.hour, current.minute)
        } catch (_: Exception) { /* 边界年份不合法组合：保留当前值 */ }
        refreshPreview()
    }

    internal fun DateTimePickerDialog.renderPillarWheels() {
        val ec = SolarTime.fromYmdHms(
            safeEcYear(current.year), current.monthValue, current.dayOfMonth,
            current.hour, current.minute, 0
        ).lunarHour.eightChar
        val cycles = com.tyme.sixtycycle.SixtyCycle.NAMES.toList()
        fun addPillar(label: String, selectedName: String, first: Boolean = false, onPick: (String) -> Unit) {
            val wrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            wrapper.addView(columnCap(label, -1, first))
            val w = WheelView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                loop = true   // 六十甲子首尾相接，无限循环
                setItems(cycles, cycles.indexOf(selectedName).coerceAtLeast(0))
                onSelectedListener = { _, value -> onPick(value) }
            }
            wrapper.addView(w)
            wheelsContainer.addView(wrapper)
        }
        var yP = ec.year.name
        var mP = ec.month.name
        var dP = ec.day.name
        var hP = ec.hour.name
        fun resolve() {
            PillarTimeResolver.resolve(yP, mP, dP, hP, current.year)?.let { current = it }
            refreshPreview()
        }
        addPillar("年柱", yP, true) { yP = it; resolve() }
        addPillar("月柱", mP) { mP = it; resolve() }
        addPillar("日柱", dP) { dP = it; resolve() }
        addPillar("时柱", hP) { hP = it; resolve() }
    }
