package com.afterow.sanyaoyi.bazi
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 行星历法图。
 *
 * 环层自外向内：年柱/岁星环（含十二地支刻度）→ 二十四节气环 → 偏移农历日盘 → 中心日盘。
 * 全图统一基准：正上方为 0°，逆时针为正；正上方 = 子 = 冬至。
 * 起点帽、当前徽记、进度弧在各环共用同一套语言，只保留一处主高亮。
 * 二十四节气按黄经换算到冬至基准（冬至 0°、立春 45°、大雪 345°）。
 */
class NatalChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    init {
        // 天体图由 onDraw 绘制；声明可访问，setData 时生成可读描述
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "出生天体图"
    }

    internal val branches = listOf(
        "子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"
    )

    /** 自「冬至」0° 起逆时针排列的二十四节气，每格 15°。 */
    internal val terms = listOf(
        "冬至", "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨", "立夏", "小满", "芒种",
        "夏至", "小暑", "大暑", "立秋", "处暑", "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪"
    )

    internal val lunarNames = listOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )

    internal val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.7f * resources.displayMetrics.density
    }
    internal val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    internal val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    internal val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    internal val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    internal val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        isFakeBoldText = true
    }
    internal val arcPath = Path()
    internal val oval = RectF()
    internal val triPath = Path()

    /** 跟随系统/应用昼夜模式 */
    private val isNight: Boolean
        get() = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    internal fun c(light: Int, dark: Int): Int = if (isNight) dark else light

    internal var dayBranch: String = "子"
    internal var yearBranch: String = "子"

    /** 当前节气在「冬至起」序列中的下标（0 = 冬至）。 */
    internal var termIndex: Int = 0

    /** 农历日（1..30）。 */
    internal var lunarDay: Int = 1

    /** 农历月名，如「冬月」「闰六月」。 */
    internal var lunarMonthLabel: String = ""

    internal var leapMonth: Boolean = false

    fun setData(
        dayBranch: String,
        yearBranch: String,
        termIndexFromSolstice: Int,
        lunarDay: Int,
        lunarMonthLabel: String = "",
        leapMonth: Boolean = false
    ) {
        this.dayBranch = dayBranch
        this.yearBranch = yearBranch
        this.termIndex = termIndexFromSolstice.coerceIn(0, 23)
        this.lunarDay = lunarDay.coerceIn(1, 30)
        this.lunarMonthLabel = lunarMonthLabel
        this.leapMonth = leapMonth
        contentDescription = buildString {
            append("出生天体图：")
            append("年支$yearBranch，日支$dayBranch，")
            append("节气${terms[termIndex]}，")
            append(if (lunarMonthLabel.isNotBlank()) "农历$lunarMonthLabel" else "农历月")
            append(if (leapMonth) "闰月" else "")
            append("第${lunarDay}日")
        }
        invalidate()
    }

    /** 自正上方逆时针第 deg 度的画布角度（弧度）。 */
    internal fun rad(deg: Float): Float = Math.toRadians(-90.0 - deg).toFloat()

    /** 第 index 项在 total 等分中的角度（度，逆时针）。 */
    internal fun degAt(index: Int, total: Int): Float = index * (360f / total)

    /** 两个角度在圆周上的最小夹角（度）。 */
    internal fun angleGapDeg(a: Float, b: Float): Float {
        val d = ((a - b) % 360f + 360f) % 360f
        return if (d > 180f) 360f - d else d
    }

    internal fun fillCircle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        fillPaint.color = color
        canvas.drawCircle(cx, cy, r, fillPaint)
    }

    internal fun strokeCircle(
        canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, width: Float
    ) {
        linePaint.color = color
        linePaint.strokeWidth = width
        canvas.drawCircle(cx, cy, r, linePaint)
    }

    /** 复用的字高度量对象，供 drawCentered 及其它绘制路径使用 */
    internal val metrics = Paint.FontMetrics()

    internal fun drawCentered(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) {
        // 复用同一个 FontMetrics 对象，避免每帧、每字都新建
        paint.getFontMetrics(metrics)
        canvas.drawText(text, x, y - (metrics.ascent + metrics.descent) / 2f, paint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // 以 1500 为基准画布，按实际尺寸等比缩放
        val s = min(width, height) / 2f / 480f
        val cx = width / 2f
        val cy = height / 2f

        stagePaint.color = c(AppColors.c(R.color.c_ffffff), AppColors.c(R.color.c_141518))
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), stagePaint)

        // 贯穿中心的极细辐条（地支分界）
        spokePaint.color = c(0x14000000, 0x1FFFFFFF)
        val spokeR = 375f * s
        for (i in 0 until 6) {
            val a = rad(degAt(i * 2, 12))
            canvas.drawLine(
                cx + spokeR * cos(a), cy + spokeR * sin(a),
                cx - spokeR * cos(a), cy - spokeR * sin(a),
                spokePaint
            )
        }

        drawYearRing(canvas, s, cx, cy)
        drawBranchLabels(canvas, s, cx, cy)
        drawTermRing(canvas, s, cx, cy)
        drawTermLabels(canvas, s, cx, cy)
        drawCurrentTermLabel(canvas, s, cx, cy)
        drawLunarDisc(canvas, s, cx, cy, rad(degAt(termIndex, 24)))
        drawSun(canvas, s, cx, cy)
    }
}
