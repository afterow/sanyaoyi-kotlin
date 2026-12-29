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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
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
    internal val initial: LocalDateTime,
    internal val onConfirm: (LocalDateTime) -> Unit
) : Dialog(context) {

    internal enum class Mode { SOLAR, LUNAR, PILLAR }

    internal var mode = Mode.SOLAR
    internal var current = initial

    internal lateinit var pillSolar: TextView
    internal lateinit var pillLunar: TextView
    internal lateinit var pillPillar: TextView
    internal val pillarCapViews = arrayOfNulls<TextView>(4)   // 年/月/日/时四列的干支标题，随滚轮动态更新
    internal lateinit var input: EditText
    internal lateinit var wheelsContainer: LinearLayout
    internal lateinit var dstSwitch: TextView
    internal var dstOn = false

    internal val dp = context.resources.displayMetrics.density
    internal fun dp(v: Float) = (v * dp).toInt()
    internal fun fmt2(v: Int) = "%02d".format(v)

    // 年份范围取 tyme4j 历法库的能力边界：1..9998。
    // 9999 及以上算八字会内部溢出，故上限收到 9998；下限 1（无公元 0 年）。
    internal val yearMin = 1
    internal val yearMax = 9998
    internal fun safeEcYear(y: Int) = y.coerceIn(yearMin, yearMax)

    // 一地一墨一强调：全部走主题属性解析，随六套主题（含深浅）整体换肤
    internal val ink = AppColors.c(R.color.app_text)          // 主文字 / 选中字
    internal val ink2 = AppColors.c(R.color.app_text_2)       // 常规次级字
    internal val ink3 = AppColors.c(R.color.app_text_3)       // 注脚字
    internal val step1 = AppColors.c(R.color.app_surface_2)   // 台阶一：分段容器 / 输入框
    internal val step2 = AppColors.c(R.color.app_surface)     // 台阶二：滚轮选中行
    internal val surface = AppColors.c(R.color.app_surface)   // 面板底色
    internal val accent = AppColors.c(R.color.app_accent)     // 确定按钮底（配白字）
    internal val onStep = AppColors.c(R.color.app_surface)    // 选中 pill 底（配 ink 字）

    // 字号三档
    internal val sizeHero = 28f      // 特大：滚轮选中（在 WheelView）
    internal val sizeBody = 15f      // 常规
    internal val sizeNote = 12f      // 注脚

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

    internal fun buildView(): View {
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
        // 窄屏（如 844×1920 一类）上三段式加两个按钮会超出一行，确定被挤出屏幕：
        // 分段放进横向滚动容器并吃掉剩余宽度，确定/今 固定靠右，任何宽度都完整可见
        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(tabs)
        }

        val nowBtn = TextView(context).apply {
            text = "今"; textSize = sizeBody; gravity = Gravity.CENTER
            setTextColor(ink2)
            background = GradientDrawable().apply { setColor(step1); shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(36f), dp(36f)).apply { marginStart = dp(8f) }
            setOnClickListener { current = LocalDateTime.now(); renderWheels() }
        }
        val okBtn = TextView(context).apply {
            text = "确定"; textSize = sizeBody; typeface = Typeface.DEFAULT_BOLD
            setTextColor(AppColors.c(R.color.on_accent)); gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(accent); cornerRadius = dp(19f).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(68f), dp(36f)).apply { marginStart = dp(8f) }
            setOnClickListener { onConfirm(current); dismiss() }
        }
        top.addView(tabScroll); top.addView(nowBtn); top.addView(okBtn)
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

    internal fun tab(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label; textSize = sizeBody; gravity = Gravity.CENTER
        setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        setOnClickListener { onClick() }
    }

    /** 列标题：干支大字 + 列名注脚，一一对应；slot 为四柱下标(0年1月2日3时)，-1 表示无
     *  placeholder=true 时渲染等高透明占位行，让无干支的列（分）与其他列标题等高，横线齐平 */
    internal fun columnCap(label: String, slot: Int, first: Boolean, placeholder: Boolean = false): LinearLayout {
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
    internal fun doQuery() {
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

    internal fun switchMode(newMode: Mode) {
        mode = newMode
        renderWheels()
    }

    internal fun updateTabStyle() {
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

    internal fun refreshPreview() {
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

}
