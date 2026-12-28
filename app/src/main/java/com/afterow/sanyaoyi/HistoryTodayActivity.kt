package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.HistoryEvent
import com.afterow.sanyaoyi.data.HistoryToday
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.databinding.ActivityHistoryTodayBinding
import com.tyme.solar.SolarTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 历史上的今天：按「月-日」翻看这一天发生过的事，顺带把这一天的历法信息摆在最上面。
 *
 * 三块内容：
 * - 日期卡：可左右翻日，下面挂农历与四柱（tyme4j 现算，不依赖任何外部数据）；
 * - 往年今日：本地卦例里同一月同一天出现过的记录，只在有货时出现；
 * - 往事：中国、世界两组事件，各自按年份由近及远。
 */
class HistoryTodayActivity : AppCompatActivity() {

    companion object {
        private val WEEKDAYS = listOf(
            "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"
        )

        fun createIntent(context: Context): Intent =
            Intent(context, HistoryTodayActivity::class.java)
    }

    private lateinit var binding: ActivityHistoryTodayBinding

    /** 当前翻到的日期；默认今天，左右箭头各挪一天 */
    internal var cursor: LocalDate = LocalDate.now()

    /** 本地卦例，供「往年今日」使用；测试可直接塞入 */
    internal var records: List<DivinationRecord> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryTodayBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        binding.backButton.setOnClickListener { finish() }
        binding.todayButton.setOnClickListener {
            cursor = LocalDate.now()
            render()
        }

        val appContext = applicationContext
        lifecycleScope.launch {
            records = withContext(Dispatchers.IO) {
                runCatching { AppDatabase.get(appContext).recordDao().getAll() }.getOrDefault(emptyList())
            }
            render()
        }
    }

    /** 翻日：跨月跨年自然顺延，非闰年会自然跳过 2 月 29 日 */
    internal fun shift(days: Long) {
        cursor = cursor.plusDays(days)
        render()
    }

    internal fun render() {
        val content = binding.historyContent
        content.removeAllViews()

        val day = HistoryToday.of(this, cursor.monthValue, cursor.dayOfMonth)
        content.addView(dateCard())
        previousYearsCard()?.let { content.addView(it) }

        if (day.isEmpty) {
            content.addView(card(null) {
                addView(bodyText("这一天还没有收录事件。可以左右翻到别的日子看看。"))
            })
        } else {
            if (day.china.isNotEmpty()) {
                content.addView(eventCard("中国 · 往事", day.china.size, day.china, R.color.app_accent))
            }
            if (day.world.isNotEmpty()) {
                content.addView(eventCard("世界 · 往事", day.world.size, day.world, R.color.app_text_3))
            }
        }

        content.addView(bodyText(
            "事件整理自维基百科公开词条，按日期归类后离线内置；只作史实索引，未逐条校勘，细节以史料为准。"
        ).apply {
            setPadding(dp(6), dp(4), dp(6), dp(10))
        })
    }

    // ---------------- 日期卡 ----------------

    private fun dateCard(): View = card(null) {
        val head = LinearLayout(this@HistoryTodayActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(arrow("‹") { shift(-1) })

        val middle = LinearLayout(this@HistoryTodayActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        middle.addView(TextView(this@HistoryTodayActivity).apply {
            text = "${cursor.monthValue} 月 ${cursor.dayOfMonth} 日"
            textSize = 26f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(AppColors.c(R.color.app_text))
        })
        middle.addView(TextView(this@HistoryTodayActivity).apply {
            text = WEEKDAYS[cursor.dayOfWeek.value - 1]
            textSize = 12f
            setTextColor(AppColors.c(R.color.app_text_3))
            setPadding(0, dp(2), 0, 0)
        })
        head.addView(middle)
        head.addView(arrow("›") { shift(1) })
        addView(head)

        lunarLine()?.let {
            addView(bodyText(it).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            })
        }
        addView(bodyText(pillarLine()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
        })
    }

    private fun arrow(symbol: String, action: () -> Unit): TextView = TextView(this).apply {
        text = symbol
        textSize = 22f
        gravity = Gravity.CENTER
        setTextColor(AppColors.c(R.color.app_accent))
        width = dp(48)
        height = dp(48)
        setOnClickListener { action() }
    }

    /** 农历一行：tyme4j 现算，算不出来就整行不显示 */
    private fun lunarLine(): String? = runCatching {
        val lunar = SolarTime.fromYmdHms(
            cursor.year, cursor.monthValue, cursor.dayOfMonth, 12, 0, 0
        ).lunarHour
        // 农历小时串末尾带「甲午时」（干支 + 时辰），卡片上只要年月日
        val raw = lunar.toString().removePrefix("农历").trim()
            .replace(Regex("[甲乙丙丁戊己庚辛壬癸]?[子丑寅卯辰巳午未申酉戌亥]时$"), "")
            .trim()
        "农历 $raw"
    }.getOrNull()?.takeIf { it.length > 3 }

    private fun pillarLine(): String = runCatching {
        val lunar = SolarTime.fromYmdHms(
            cursor.year, cursor.monthValue, cursor.dayOfMonth, 12, 0, 0
        ).lunarHour
        "四柱 " + lunar.eightChar.toString().trim()
    }.getOrDefault("")

    // ---------------- 往年今日 ----------------

    /**
     * 本地卦例里「同一月同日、往年」的记录。没有就不显示卡片，
     * 所以新用户看不到这块，也不浪费版面。
     */
    private fun previousYearsCard(): View? {
        val earlier = records.mapNotNull { record ->
            val at = parse(record.dateTime) ?: return@mapNotNull null
            if (at.monthValue != cursor.monthValue || at.dayOfMonth != cursor.dayOfMonth) return@mapNotNull null
            if (at.year >= cursor.year) return@mapNotNull null
            at.year to record
        }.sortedByDescending { it.first }.take(3)
        if (earlier.isEmpty()) return null

        return card("往年今日") {
            addView(bodyText("这些年，同一天你起过的卦").apply { setPadding(0, dp(2), 0, dp(6)) })
            earlier.forEach { (year, record) ->
                addView(bodyText(
                    "$year 年 · ${record.manGua} · ${Verification.label(record.verification)}" +
                        (record.question.takeIf { it.isNotBlank() }?.let { " · 所问「$it」" } ?: "")
                ).apply {
                    setTextColor(AppColors.c(R.color.app_text))
                    textSize = 13f
                    setPadding(0, dp(3), 0, dp(3))
                })
            }
        }
    }

    private fun parse(iso: String?): LocalDateTime? =
        iso?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    // ---------------- 事件列表 ----------------

    private fun eventCard(title: String, count: Int, events: List<HistoryEvent>, yearColor: Int): View =
        card(title) {
            addView(bodyText("共 $count 条，年份由近及远").apply { setPadding(0, dp(2), 0, dp(6)) })
            events.forEachIndexed { index, event ->
                if (index > 0) addView(divider())
                addView(eventRow(event, yearColor))
            }
        }

    private fun eventRow(event: HistoryEvent, yearColor: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(7), 0, dp(7))
        }
        row.addView(TextView(this).apply {
            text = "${event.year}"
            textSize = 12f
            setTextColor(AppColors.c(yearColor))
            width = dp(48)
            setPadding(0, dp(2), dp(6), 0)
        })
        row.addView(TextView(this).apply {
            text = event.text
            textSize = 14f
            setTextColor(AppColors.c(R.color.app_text))
            setLineSpacing(dp(3).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        return row
    }

    private fun divider(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ).apply { topMargin = dp(2) }
        setBackgroundColor(AppColors.c(R.color.app_sep))
    }

    // ---------------- 排版工具（与应验看板同款） ----------------

    private fun card(title: String?, build: LinearLayout.() -> Unit): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = androidx.core.content.ContextCompat.getDrawable(this@HistoryTodayActivity, R.drawable.card_white)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        if (title != null) {
            box.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(AppColors.c(R.color.app_text))
                setPadding(0, 0, 0, dp(4))
            })
        }
        box.build()
        return box
    }

    private fun bodyText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(AppColors.c(R.color.app_text_3))
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    internal fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
