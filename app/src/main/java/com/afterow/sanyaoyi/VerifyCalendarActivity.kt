package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.tyme.solar.SolarDay
import com.tyme.sixtycycle.SixtyCycleDay
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.databinding.ActivityVerifyCalendarBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * 应期日历 / 应验地图：按月回顾卦例的应验情况。
 * 月历上有记录的日期带彩色圆点（应验/部分/未验/待验证），点选查看当天卦例详情。
 */
class VerifyCalendarActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, VerifyCalendarActivity::class.java)
    }

    private lateinit var binding: ActivityVerifyCalendarBinding
    private var allRecords: List<DivinationRecord> = emptyList()
    private var yearMonth: YearMonth = YearMonth.now()
    private var selectedDate: LocalDate? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVerifyCalendarBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.calendarRoot) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        binding.backButton.setOnClickListener { finish() }
        binding.todayButton.setOnClickListener {
            yearMonth = YearMonth.now()
            selectedDate = null
            render()
        }
        binding.prevMonth.setOnClickListener {
            yearMonth = yearMonth.minusMonths(1)
            selectedDate = null
            render()
        }
        binding.nextMonth.setOnClickListener {
            yearMonth = yearMonth.plusMonths(1)
            selectedDate = null
            render()
        }

        loadRecords()
    }

    private fun loadRecords() {
        val ctx = applicationContext
        lifecycleScope.launch {
            allRecords = withContext(Dispatchers.IO) {
                runCatching { AppDatabase.get(ctx).recordDao().getAll() }.getOrDefault(emptyList())
            }
            render()
        }
    }

    /** 浮窗保存/删除后：重读卦例并重绘月历与详情 */
    private fun reloadAfterEdit() {
        loadRecords()
    }

    /** 取记录的起卦日期（dateTime 为 LocalDateTime 字符串） */
    private fun DivinationRecord.recordDate(): LocalDate? =
        runCatching { LocalDateTime.parse(dateTime).toLocalDate() }.getOrNull()

    /** 干支按五行着色：天干、地支分别取各自五行色，与八字排盘页一致 */
    private fun coloredGanZhi(day: SixtyCycleDay): CharSequence {
        val sixty = day.sixtyCycle
        val sb = SpannableStringBuilder()
        val stemStart = sb.length
        sb.append(sixty.heavenStem.name)
        sb.setSpan(
            ForegroundColorSpan(ElementColors.of(sixty.heavenStem.element.name)),
            stemStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        val branchStart = sb.length
        sb.append(sixty.earthBranch.name)
        sb.setSpan(
            ForegroundColorSpan(ElementColors.of(sixty.earthBranch.element.name)),
            branchStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return sb
    }

    private fun render() {
        binding.monthTitle.text = "${yearMonth.year}年${yearMonth.monthValue}月"

        // 只统计本月记录：起卦日期只解析一次，filter 与 groupBy 共用结果
        val datedRecords = allRecords.mapNotNull { rec ->
            rec.recordDate()?.let { rec to it }
        }.filter { (_, d) ->
            d.year == yearMonth.year && d.monthValue == yearMonth.monthValue
        }
        val monthRecords = datedRecords.map { it.first }
        binding.statYes.text = monthRecords.count { it.verification == Verification.YES }.toString()
        binding.statPart.text = monthRecords.count { it.verification == Verification.PART }.toString()
        binding.statNo.text = monthRecords.count { it.verification == Verification.NO }.toString()
        binding.statPending.text = monthRecords.count { it.verification == Verification.PENDING }.toString()

        // 日期 -> 当天状态集合（同一天多卦时，优先级 应验 > 部分 > 未验 > 待验证）
        val byDate = datedRecords.groupBy({ it.second }) { it.first }
        drawCalendar(byDate)
        renderDetail(byDate)
    }

    /** 当天出现过的所有状态颜色（去重，按应验→部分→未验→待验证排序），用于多色圆点并排 */
    private fun dotColors(records: List<DivinationRecord>): List<Int> {
        val states = records.map { it.verification }.toSet()
        val order = listOf(Verification.YES, Verification.PART, Verification.NO, Verification.PENDING)
        return order.filter { it in states }.map { stateColor(it) }
    }

    private fun drawCalendar(byDate: Map<LocalDate, List<DivinationRecord>>) {
        val grid = binding.calendarGrid
        grid.removeAllViews()
        val firstDay = yearMonth.atDay(1)
        // Calendar 周日=0..周六=6；Java DayOfWeek 周一=1..周日=7 → 换算
        val startOffset = (firstDay.dayOfWeek.value % 7) // 周日=0
        val daysInMonth = yearMonth.lengthOfMonth()
        val cellHeight = 56.dp()

        fun addCell() {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = cellHeight
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
            }
            grid.addView(cell)
        }
        repeat(startOffset) { addCell() }

        val today = LocalDate.now()
        // 只算一次：月初第一天的干支，之后每天用 next(1) 纯内存递增，避免 31 次历法换算
        var cycleDay = SixtyCycleDay.fromSolarDay(
            SolarDay.fromYmd(yearMonth.year, yearMonth.monthValue, 1)
        )
        for (day in 1..daysInMonth) {
            val date = yearMonth.atDay(day)
            val records = byDate[date].orEmpty()
            val isSelected = date == selectedDate
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = records.isNotEmpty()
                isFocusable = records.isNotEmpty()
                tag = "cal_${yearMonth.year}-${yearMonth.monthValue}-$day"
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = cellHeight
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                if (isSelected) setBackgroundResource(R.drawable.bg_verify_yes)
                setOnClickListener {
                    if (records.isNotEmpty()) {
                        selectedDate = date
                        drawCalendar(byDate)
                        renderDetail(byDate)
                    }
                }
            }
            val num = TextView(this).apply {
                text = day.toString()
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(when {
                    isSelected -> AppColors.c(R.color.c_2e7d32)
                    date == today -> AppColors.c(R.color.app_accent)
                    else -> AppColors.c(R.color.app_text)
                })
                if (isSelected) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            // 日期行：数字居中，条数角标浮在右上角（不占圆点行的空间）
            cell.addView(android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                addView(num, android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.CENTER })
                if (records.size > 1) {
                    addView(TextView(this@VerifyCalendarActivity).apply {
                        text = records.size.toString()
                        tag = "count_${records.size}"
                        textSize = 9f
                        setTextColor(AppColors.c(R.color.app_text_3))
                    }, android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.END
                        marginEnd = 6.dp()
                    })
                }
            })
            // 万年历式日干支：天干地支按五行着色（与排盘页一致）
            cell.addView(TextView(this).apply {
                text = coloredGanZhi(cycleDay)
                textSize = 10f
                gravity = Gravity.CENTER
            })
            cycleDay = cycleDay.next(1)
            if (records.isNotEmpty()) {
                // 多色圆点并排：当天有哪几种状态就画几个对应颜色的点（去重）
                val colors = dotColors(records)
                // 外层 FrameLayout 撑满格宽，让圆点行严格居中；数字角标浮在右上角，不占圆点行空间
                cell.addView(android.widget.FrameLayout(this).apply {
                    tag = "dots_${colors.size}"
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 2.dp() }
                    // 圆点行：水平居中
                    addView(LinearLayout(this@VerifyCalendarActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER
                        tag = "dotRow"
                        colors.forEachIndexed { idx, color ->
                            addView(View(this@VerifyCalendarActivity).apply {
                                tag = "dot_$idx"
                                layoutParams = LinearLayout.LayoutParams(6.dp(), 6.dp()).apply {
                                    if (idx > 0) marginStart = 2.dp()
                                }
                                background = android.graphics.drawable.GradientDrawable().apply {
                                    shape = android.graphics.drawable.GradientDrawable.OVAL
                                    setColor(color)
                                }
                            })
                        }
                    }, android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
                    ).apply { gravity = Gravity.CENTER })
                })
            }
            grid.addView(cell)
        }
    }

    private fun renderDetail(byDate: Map<LocalDate, List<DivinationRecord>>) {
        val date = selectedDate
        val dayRecords = date?.let { byDate[it] }
        if (dayRecords.isNullOrEmpty()) {
            binding.detailCard.visibility = View.GONE
            binding.calendarEmpty.visibility = View.VISIBLE
            return
        }
        val records = dayRecords.sortedByDescending { it.createdAt }
        binding.calendarEmpty.visibility = View.GONE
        binding.detailCard.visibility = View.VISIBLE
        binding.detailDate.text = "${date.monthValue}月${date.dayOfMonth}日 的卦例"
        binding.detailCount.text = "共 ${records.size} 条"

        val list = binding.detailList
        list.removeAllViews()
        records.forEachIndexed { index, rec ->
            val item = layoutInflater.inflate(R.layout.item_verify_record, list, false)
            // 点条目弹出编辑浮窗：可修改应验结果/时间、所问、断语、后续发展
            item.isClickable = true
            item.isFocusable = true
            val ta = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            item.foreground = ta.getDrawable(0)
            ta.recycle()
            item.setOnClickListener {
                RecordEditorSheet.edit(this, rec.id) { reloadAfterEdit() }.show()
            }
            item.findViewById<TextView>(R.id.itemGua).text = "${rec.manGua} 之 ${rec.bianGua}"
            item.findViewById<TextView>(R.id.itemQuestion).text = rec.question.takeIf { it.isNotBlank() }
                ?.let { "所问：$it" } ?: "（未填写所问之事）"

            val badge = item.findViewById<TextView>(R.id.itemBadge)
            val stateColor = stateColor(rec.verification)
            badge.text = Verification.label(rec.verification)
            badge.setTextColor(stateColor)
            badge.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 12.dp().toFloat()
                setColor(android.graphics.Color.argb(
                    26,
                    android.graphics.Color.red(stateColor),
                    android.graphics.Color.green(stateColor),
                    android.graphics.Color.blue(stateColor)
                ))
            }

            item.findViewById<TextView>(R.id.itemFollow).text = buildFollowText(rec)
            item.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (index > 0) topMargin = 8.dp() }
            list.addView(item)
        }
    }

    /** 状态对应颜色：应验绿/部分橙/未验红/待验证灰 */
    private fun stateColor(verification: String): Int = when (verification) {
        Verification.YES -> AppColors.c(R.color.c_2e7d32)
        Verification.PART -> AppColors.c(R.color.verify_orange)
        Verification.NO -> AppColors.c(R.color.bazi_red)
        else -> AppColors.c(R.color.app_text_3)
    }

    private fun buildFollowText(rec: com.afterow.sanyaoyi.data.DivinationRecord): String {
        val verifyLine = if (rec.verifyDate.isNotBlank()) "应验于 ${rec.verifyDate}：" else "记录："
        val follow = rec.feedback.takeIf { it.isNotBlank() } ?: "（尚未补记后续发展）"
        return verifyLine + follow
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()
}
