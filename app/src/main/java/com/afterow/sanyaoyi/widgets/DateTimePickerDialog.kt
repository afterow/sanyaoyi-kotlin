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
 * 视觉：紫垣风格——象牙/深紫纸底 + 单一紫色强调（渐变按钮/选中态），
 * 两级淡紫台阶代替细线；字号收成特大（滚轮选中）/常规/注脚三档。
 * 日夜双主题随 Appearance 反色。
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

    // 紫垣风格：象牙/深紫纸底 + 单一紫色强调；两级淡紫台阶代替细线。日夜双主题
    private val dark = Appearance.isDark(context)
    private val paper = if (dark) 0xFF1B1726.toInt() else 0xFFFFFCF8.toInt()     // 纸底：深紫 / 象牙白
    private val ink = if (dark) 0xFFF0EBF7.toInt() else 0xFF2C2540.toInt()       // 主文字：浅紫白 / 深紫近黑
    private val ink2 = if (dark) 0xFFB9B0C9.toInt() else 0xFF7A7390.toInt()      // 次级字：灰紫
    private val ink3 = if (dark) 0xFF857C99.toInt() else 0xFFADA7BE.toInt()      // 注脚字：淡灰紫
    private val accent = if (dark) 0xFFA98BEE.toInt() else 0xFF6E4BD6.toInt()    // 强调紫：亮紫 / 紫垣紫
    private val accentDeep = if (dark) 0xFF7B57C9.toInt() else 0xFF5736BD.toInt()// 渐变末端
    private val accentSoft = if (dark) 0xFF2E2442.toInt() else 0xFFF1ECFB.toInt()// 选中底 / 胶囊（极淡紫）
    private val step1 = if (dark) 0xFF252038.toInt() else 0xFFF5F2FA.toInt()     // 台阶一：分段容器 / 输入框
    private val onStep = if (dark) 0xFF322A47.toInt() else Color.WHITE           // 选中 pill 底

    /** 紫垣渐变：左上 → 右下，浅紫到深紫 */
    private fun purpleGradient(radius: Float) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(accent, accentDeep)
    ).apply { cornerRadius = radius }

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
                setColor(paper)
                cornerRadii = floatArrayOf(
                    24f * dp(1f), 24f * dp(1f), 0f, 0f, 0f, 0f, 0f, 0f
                )
            }
            setPadding(dp(20f), dp(20f), dp(20f), dp(24f))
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
            setTextColor(accent)
            background = GradientDrawable().apply { setColor(accentSoft); shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(38f), dp(38f)).apply { marginStart = dp(10f) }
            setOnClickListener { current = LocalDateTime.now(); renderWheels() }
        }
        val okBtn = TextView(context).apply {
            text = "确定"; textSize = sizeBody; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = purpleGradient(dp(19f).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(80f), dp(40f)).apply { marginStart = dp(10f) }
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
            background = GradientDrawable().apply {
                setColor(step1)
                cornerRadius = dp(21f).toFloat()
                setStroke(dp(1f), accentSoft)
            }
            setPadding(dp(18f), dp(11f), dp(14f), dp(11f))
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f)
        }
        val queryBtn = TextView(context).apply {
            text = "查询"; textSize = sizeBody; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = purpleGradient(dp(21f).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(72f), dp(42f)).apply { marginStart = dp(8f) }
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
            text = "夏令时  关"; textSize = sizeNote; setTextColor(accent)
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            setPadding(dp(16f), dp(7f), dp(16f), dp(7f))
            background = GradientDrawable().apply {
                setColor(accentSoft)
                cornerRadius = dp(16f).toFloat()
                setStroke(dp(1f), accent)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10f); gravity = Gravity.END }
            setOnClickListener {
                dstOn = !dstOn
                text = if (dstOn) "夏令时  开" else "夏令时  关"
                background = GradientDrawable().apply {
                    setColor(if (dstOn) accent else accentSoft)
                    cornerRadius = dp(16f).toFloat()
                    setStroke(dp(1f), accent)
                }
                setTextColor(if (dstOn) Color.WHITE else accent)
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
                setTextColor(accent)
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
                if (y in 1900..2100 && mo in 1..12 && d in 1..31 && h in 0..23 && mi in 0..59) {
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
            t.setTextColor(if (active) accent else ink3)
            t.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        style(pillSolar, mode == Mode.SOLAR)
        style(pillLunar, mode == Mode.LUNAR)
        style(pillPillar, mode == Mode.PILLAR)
    }

    private fun refreshPreview() {
        val ec = SolarTime.fromYmdHms(
            current.year, current.monthValue, current.dayOfMonth,
            current.hour, current.minute, 0
        ).lunarHour.eightChar
        // 四柱一一对应到年/月/日/时四列标题
        val names = listOf(ec.year.name, ec.month.name, ec.day.name, ec.hour.name)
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
        slot: Int = -1, first: Boolean = false, onPick: (Int) -> Unit
    ): WheelView {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        }
        wrapper.addView(columnCap(label, slot, first, placeholder = slot == -1))
        // 标题下方横线贯通全部五列（分列用等高占位行保证齐平）
        wrapper.addView(View(context).apply {
            setBackgroundColor(accentSoft)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, maxOf(dp(1f), 1)
            ).apply { topMargin = dp(2f); bottomMargin = dp(6f) }
        })
        val w = WheelView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setItems(items, selected)
            onSelectedListener = { index, _ -> onPick(index) }
        }
        wrapper.addView(w)
        wheelsContainer.addView(wrapper)
        return w
    }

    private fun renderSolarWheels() {
        val years = (1900..2100).map { "$it" }
        val months = (1..12).map { fmt2(it) }
        addWheel("年", 1.2f, years, current.year - 1900, slot = 0) { idx ->
            val y = 1900 + idx
            val d = minOf(current.dayOfMonth, YearMonth.of(y, current.monthValue).lengthOfMonth())
            current = current.withYear(y).withDayOfMonth(d)
            onDateChanged()
        }
        addWheel("月", 0.85f, months, current.monthValue - 1, slot = 1) { idx ->
            val m = idx + 1
            val d = minOf(current.dayOfMonth, YearMonth.of(current.year, m).lengthOfMonth())
            current = current.withMonth(m).withDayOfMonth(d)
            onDateChanged()
        }
        addWheel("日", 0.85f, (1..31).map { fmt2(it) }, current.dayOfMonth - 1, slot = 2) { idx ->
            val dim = YearMonth.of(current.year, current.monthValue).lengthOfMonth()
            current = current.withDayOfMonth(minOf(idx + 1, dim))
            onDateChanged()
        }
        addWheel("时", 0.85f, (0..23).map { fmt2(it) }, current.hour, slot = 3) { idx ->
            current = current.withHour(idx); onDateChanged()
        }
        addWheel("分", 0.85f, (0..59).map { fmt2(it) }, current.minute, first = false) { idx ->
            current = current.withMinute(idx); onDateChanged()
        }
    }

    private fun onDateChanged() = refreshPreview()

    private fun renderLunarWheels() {
        val lh = SolarTime.fromYmdHms(
            current.year, current.monthValue, current.dayOfMonth, current.hour, current.minute, 0
        ).lunarHour
        val lunarYear = lh.lunarDay.lunarMonth.lunarYear.year
        val lunarMonthObj = lh.lunarDay.lunarMonth
        val years = (1900..2100).map { "$it" }
        addWheel("年", 1.1f, years, (lunarYear - 1900).coerceIn(0, 200), slot = 0) { idx ->
            applyLunar(idx + 1900, lunarMonthObj.monthWithLeap, lh.lunarDay.day)
        }
        val monthObjs = com.tyme.lunar.LunarYear.fromYear(lunarYear).months
        val monthLabels = monthObjs.map { m ->
            (if (m.month < 0) "闰" else "") + com.tyme.lunar.LunarMonth.NAMES[abs(m.month) - 1]
        }
        val curMonthIdx = monthObjs.indexOfFirst {
            it.monthWithLeap == lunarMonthObj.monthWithLeap
        }.coerceAtLeast(0)
        addWheel("月", 1f, monthLabels, curMonthIdx, slot = 1) { idx ->
            applyLunar(lunarYear, monthObjs[idx].monthWithLeap, minOf(lh.lunarDay.day, monthObjs[idx].dayCount))
        }
        val dayLabels = (1..monthObjs[curMonthIdx].dayCount).map { com.tyme.lunar.LunarDay.NAMES[it - 1] }
        addWheel("日", 0.95f, dayLabels, (lh.lunarDay.day - 1).coerceIn(0, dayLabels.size - 1), slot = 2) { idx ->
            applyLunar(lunarYear, lunarMonthObj.monthWithLeap, idx + 1)
        }
        addWheel("时", 0.85f, (0..23).map { fmt2(it) }, current.hour, slot = 3) { idx ->
            current = current.withHour(idx); onDateChanged()
        }
        addWheel("分", 0.85f, (0..59).map { fmt2(it) }, current.minute) { idx ->
            current = current.withMinute(idx); onDateChanged()
        }
    }

    private fun applyLunar(lunarYear: Int, monthWithLeap: Int, day: Int) {
        val ld = com.tyme.lunar.LunarDay.fromYmd(lunarYear, monthWithLeap, day)
        val sd = ld.solarDay
        current = LocalDateTime.of(sd.year, sd.month, sd.day, current.hour, current.minute)
        refreshPreview()
    }

    private fun renderPillarWheels() {
        val ec = SolarTime.fromYmdHms(
            current.year, current.monthValue, current.dayOfMonth, current.hour, current.minute, 0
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
