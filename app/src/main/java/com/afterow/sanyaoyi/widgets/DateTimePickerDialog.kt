package com.afterow.sanyaoyi.widgets

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.afterow.sanyaoyi.Appearance
import com.afterow.sanyaoyi.utils.PillarTimeResolver
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.abs

/**
 * 时间选择器：公历 / 农历 / 四柱 三模式。
 *
 * 视觉纪律（taste）：一地一墨一强调；底色台阶代替细线；字号收成
 * 特大（滚轮选中）/常规/注脚三档；无渐变、无静止阴影、无装饰图标。
 */
class DateTimePickerDialog(
    context: Context,
    private val initial: LocalDateTime,
    private val onConfirm: (LocalDateTime) -> Unit
) : Dialog(context) {

    private enum class Mode { SOLAR, LUNAR, PILLAR }

    private var mode = Mode.SOLAR
    private var current = initial

    private lateinit var pillSolar: TextView
    private lateinit var pillLunar: TextView
    private lateinit var pillPillar: TextView
    private val pillarCapViews = arrayOfNulls<TextView>(4)   // 年/月/日/时四列的干支标题，随滚轮动态更新
    private lateinit var input: EditText
    private lateinit var wheelsContainer: LinearLayout
    private lateinit var dstSwitch: TextView
    private var dstOn = false

    private val dp = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * dp).toInt()
    private fun fmt2(v: Int) = "%02d".format(v)

    // 年份范围取 tyme4j 历法库的能力边界：1..9998。
    // 9999 及以上算八字会内部溢出，故上限收到 9998；下限 1（无公元 0 年）。
    private val yearMin = 1
    private val yearMax = 9998
    private fun safeEcYear(y: Int) = y.coerceIn(yearMin, yearMax)

    // 一地一墨一强调：随 Night 反色。地=白/深，台阶=冷灰两级，墨=近黑/浅
    private val dark = Appearance.isDark(context)
    private val ink = if (dark) 0xFFEDEAE3.toInt() else 0xFF16161A.toInt()       // 主文字 / 选中字
    private val ink2 = if (dark) 0xFFB6B6B3.toInt() else 0xFF6E6E73.toInt()      // 常规次级字
    private val ink3 = if (dark) 0xFF8A8B8F.toInt() else 0xFFAEAEB2.toInt()      // 注脚字
    private val step1 = if (dark) 0xFF2C2C2E.toInt() else 0xFFF2F2F5.toInt()     // 台阶一：分段容器 / 输入框
    private val step2 = if (dark) 0xFF1C1C1E.toInt() else 0xFFECECF0.toInt()     // 台阶二：滚轮选中行
    private val surface = if (dark) 0xFF1C1C1E.toInt() else Color.WHITE          // 面板底色
    private val accent = if (dark) 0xFF2E7D32.toInt() else 0xFF16161A.toInt()    // 确定按钮底（配白字）
    private val onStep = if (dark) 0xFF3A3A3C.toInt() else Color.WHITE           // 选中 pill 底（配 ink 字）

    // 字号三档
    private val sizeHero = 28f      // 特大：滚轮选中（在 WheelView）
    private val sizeBody = 15f      // 常规
    private val sizeNote = 12f      // 注脚

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(buildView())
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
        }
        renderWheels()
    }

    private fun buildView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadii = floatArrayOf(
                    18f * dp(1f), 18f * dp(1f), 18f * dp(1f), 18f * dp(1f), 0f, 0f, 0f, 0f
                )
            }
            setPadding(dp(20f), dp(18f), dp(20f), dp(20f))
        }

        // —— 顶栏：模式分段 + 今 + 确定（墨底白字，唯一强调）——
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val tabs = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply { setColor(step1); cornerRadius = dp(22f).toFloat() }
            setPadding(dp(3f), dp(3f), dp(3f), dp(3f))
        }
        pillSolar = tab("公历") { switchMode(Mode.SOLAR) }
        pillLunar = tab("农历") { switchMode(Mode.LUNAR) }
        pillPillar = tab("四柱") { switchMode(Mode.PILLAR) }
        tabs.addView(pillSolar); tabs.addView(pillLunar); tabs.addView(pillPillar)
        tabs.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )

        val nowBtn = TextView(context).apply {
            text = "今"; textSize = sizeBody; gravity = Gravity.CENTER
            setTextColor(ink2)
            background = GradientDrawable().apply { setColor(step1); shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(38f), dp(38f)).apply { marginStart = dp(10f) }
            setOnClickListener { current = LocalDateTime.now(); renderWheels() }
        }
        val okBtn = TextView(context).apply {
            text = "确定"; textSize = sizeBody; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(accent); cornerRadius = dp(19f).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(76f), dp(38f)).apply { marginStart = dp(10f) }
            setOnClickListener { onConfirm(current); dismiss() }
        }
        top.addView(tabs); top.addView(nowBtn); top.addView(okBtn)
        root.addView(top)

        // —— 输入查询行 ——
        val inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(18f) }
        }
        input = EditText(context).apply {
            hint = "输入出生年月日时分(格式199303270255)"
            textSize = sizeNote
            setTextColor(ink)
            setHintTextColor(ink3)
            background = GradientDrawable().apply { setColor(step1); cornerRadius = dp(20f).toFloat() }
            setPadding(dp(18f), dp(11f), dp(14f), dp(11f))
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f)
        }
        val queryBtn = TextView(context).apply {
            text = "查询"; textSize = sizeBody; gravity = Gravity.CENTER
            setTextColor(ink)
            background = GradientDrawable().apply { setColor(step1); cornerRadius = dp(20f).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(68f), dp(42f)).apply { marginStart = dp(8f) }
            setOnClickListener { doQuery() }
        }
        inputRow.addView(input); inputRow.addView(queryBtn)
        root.addView(inputRow)

        // —— 滚轮（上方留白分隔，不用细线）——
        wheelsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(18f); bottomMargin = dp(8f) }
        }
        root.addView(wheelsContainer)

        // —— 夏令时（纯文字，无装饰图标；留白分隔）——
        dstSwitch = TextView(context).apply {
            text = "夏令时  关"; textSize = sizeNote; setTextColor(ink2)
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
            background = GradientDrawable().apply { setColor(step1); cornerRadius = dp(16f).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f); gravity = Gravity.END }
            setOnClickListener {
                dstOn = !dstOn
                text = if (dstOn) "夏令时  开" else "夏令时  关"
            }
        }
        root.addView(dstSwitch)
        return root
    }

    private fun tab(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label; textSize = sizeBody; gravity = Gravity.CENTER
        setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
        setOnClickListener { onClick() }
    }

    /** 列标题：干支大字 + 列名注脚，一一对应；slot 为四柱下标(0年1月2日3时)，-1 表示无
     *  placeholder=true 时渲染等高透明占位行，让无干支的列（分）与其他列标题等高，横线齐平 */
    private fun columnCap(label: String, slot: Int, first: Boolean, placeholder: Boolean = false): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8f) }
        }
        if (slot in 0..3) {
            val gan = TextView(context).apply {
                textSize = sizeBody + 1f
                setTextColor(ink)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            pillarCapViews[slot] = gan
            col.addView(gan)
        } else if (placeholder) {
            col.addView(TextView(context).apply {
                text = "　"; textSize = sizeBody + 1f
            })
        }
        val name = TextView(context).apply {
            text = label
            textSize = sizeNote
            setTextColor(if (first) ink2 else ink3)
            gravity = Gravity.CENTER
        }
        col.addView(name)
        return col
    }

    /** 输入查询：yyyyMMddHHmm，如 199303270255 */
    private fun doQuery() {
        val s = input.text?.toString()?.trim().orEmpty()
        if (s.length == 12 && s.all { it.isDigit() }) {
            try {
                val y = s.substring(0, 4).toInt()
                val mo = s.substring(4, 6).toInt()
                val d = s.substring(6, 8).toInt()
                val h = s.substring(8, 10).toInt()
                val mi = s.substring(10, 12).toInt()
                if (y in yearMin..yearMax && mo in 1..12 && d in 1..31 && h in 0..23 && mi in 0..59) {
                    val safeD = minOf(d, YearMonth.of(y, mo).lengthOfMonth())
                    current = LocalDateTime.of(y, mo, safeD, h, mi)
                    renderWheels()
                    return
                }
            } catch (_: Exception) { }
        }
        Toast.makeText(context, "格式：如 199303270255", Toast.LENGTH_SHORT).show()
    }

    private fun switchMode(newMode: Mode) {
        mode = newMode
        renderWheels()
    }

    private fun updateTabStyle() {
        fun style(t: TextView, active: Boolean) {
            t.background = if (active) GradientDrawable().apply {
                setColor(onStep); cornerRadius = dp(19f).toFloat()
            } else null
            t.setTextColor(if (active) ink else ink3)
            t.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        style(pillSolar, mode == Mode.SOLAR)
        style(pillLunar, mode == Mode.LUNAR)
        style(pillPillar, mode == Mode.PILLAR)
    }

    private fun refreshPreview() {
        // 年份已在 1..9998 内；此处仍做钳制与兜底，防止异常数据导致历法库抛错
        val names = try {
            val ec = SolarTime.fromYmdHms(
                safeEcYear(current.year), current.monthValue, current.dayOfMonth,
                current.hour, current.minute, 0
            ).lunarHour.eightChar
            listOf(ec.year.name, ec.month.name, ec.day.name, ec.hour.name)
        } catch (_: Exception) {
            listOf("—", "—", "—", "—")
        }
        // 四柱一一对应到年/月/日/时四列标题
        names.forEachIndexed { i, n -> pillarCapViews.getOrNull(i)?.text = n }
    }

    private fun renderWheels() {
        updateTabStyle()
        wheelsContainer.removeAllViews()
        pillarCapViews.fill(null)
        when (mode) {
            Mode.SOLAR -> renderSolarWheels()
            Mode.LUNAR -> renderLunarWheels()
            Mode.PILLAR -> renderPillarWheels()
        }
        refreshPreview()
    }

    private fun addWheel(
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
            setBackgroundColor(0xFFDEDEE4.toInt())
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

    private fun renderSolarWheels() {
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

    private fun onDateChanged() = refreshPreview()

    private fun renderLunarWheels() {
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
    private fun wrapIdx(idx: Int, size: Int): Int = ((idx % size) + size) % size

    private fun applyLunar(lunarYear: Int, monthWithLeap: Int, day: Int) {
        try {
            val ld = com.tyme.lunar.LunarDay.fromYmd(lunarYear, monthWithLeap, day)
            val sd = ld.solarDay
            current = LocalDateTime.of(sd.year, sd.month, sd.day, current.hour, current.minute)
        } catch (_: Exception) { /* 边界年份不合法组合：保留当前值 */ }
        refreshPreview()
    }

    private fun renderPillarWheels() {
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
}
