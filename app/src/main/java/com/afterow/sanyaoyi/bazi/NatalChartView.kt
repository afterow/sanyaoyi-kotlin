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

    private val branches = listOf(
        "子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥"
    )

    /** 自「冬至」0° 起逆时针排列的二十四节气，每格 15°。 */
    private val terms = listOf(
        "冬至", "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨", "立夏", "小满", "芒种",
        "夏至", "小暑", "大暑", "立秋", "处暑", "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪"
    )

    private val lunarNames = listOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )

    private val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.7f * resources.displayMetrics.density
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        isFakeBoldText = true
    }
    private val arcPath = Path()
    private val oval = RectF()
    private val triPath = Path()

    /** 跟随系统/应用昼夜模式 */
    private val isNight: Boolean
        get() = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun c(light: Int, dark: Int): Int = if (isNight) dark else light

    private var dayBranch: String = "子"
    private var yearBranch: String = "子"

    /** 当前节气在「冬至起」序列中的下标（0 = 冬至）。 */
    private var termIndex: Int = 0

    /** 农历日（1..30）。 */
    private var lunarDay: Int = 1

    /** 农历月名，如「冬月」「闰六月」。 */
    private var lunarMonthLabel: String = ""

    private var leapMonth: Boolean = false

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
    private fun rad(deg: Float): Float = Math.toRadians(-90.0 - deg).toFloat()

    /** 第 index 项在 total 等分中的角度（度，逆时针）。 */
    private fun degAt(index: Int, total: Int): Float = index * (360f / total)

    /** 两个角度在圆周上的最小夹角（度）。 */
    private fun angleGapDeg(a: Float, b: Float): Float {
        val d = ((a - b) % 360f + 360f) % 360f
        return if (d > 180f) 360f - d else d
    }

    private fun fillCircle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        fillPaint.color = color
        canvas.drawCircle(cx, cy, r, fillPaint)
    }

    private fun strokeCircle(
        canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, width: Float
    ) {
        linePaint.color = color
        linePaint.strokeWidth = width
        canvas.drawCircle(cx, cy, r, linePaint)
    }

    private fun drawCentered(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) {
        val fm = paint.fontMetrics
        canvas.drawText(text, x, y - (fm.ascent + fm.descent) / 2f, paint)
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

    // ---------------------------------------------------------------- 外环

    /** 年柱/岁星环：浅底整环 + 十二地支刻度点 + 立春起点帽 + 当前年支徽记。 */
    private fun drawYearRing(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        val inner = 315f * s
        val outer = 375f * s
        val mid = (inner + outer) / 2f

        bandPaint.color = c(AppColors.c(R.color.c_f7f6f4), AppColors.c(R.color.c_23262b))
        bandPaint.strokeWidth = outer - inner
        canvas.drawCircle(cx, cy, mid, bandPaint)

        // 十二地支刻度点（等分圆，不做第二套进度）
        fillPaint.color = c(AppColors.c(R.color.c_dcd8d0), AppColors.c(R.color.c_3a3d42))
        for (i in 0 until 12) {
            val a = rad(degAt(i, 12))
            canvas.drawCircle(
                cx + mid * cos(a), cy + mid * sin(a),
                3.2f * s, fillPaint
            )
        }

        // 起点帽：立春 45°
        drawStartCap(canvas, s, cx, cy, degAt(3, 24), mid)

        // 当前年支徽记：外扩双圈 + 「木」
        val curDeg = degAt(branches.indexOf(yearBranch).coerceAtLeast(0), 12)
        val a = rad(curDeg)
        val bx = cx + mid * cos(a)
        val by = cy + mid * sin(a)
        currentRings(canvas, s, bx, by, 25f * s)
        fillCircle(canvas, bx, by, 21f * s, c(AppColors.c(R.color.c_fdf4e6), AppColors.c(R.color.c_2e2a22)))
        strokeCircle(
            canvas, bx, by, 21f * s,
            c(AppColors.c(R.color.c_d8c79e), AppColors.c(R.color.c_6a5e42)), 0.8f * s
        )
        boldPaint.color = c(AppColors.c(R.color.c_8d6e2f), AppColors.c(R.color.c_d9be84))
        boldPaint.textSize = 22f * s
        drawCentered(canvas, "木", bx, by, boldPaint)
    }

    /** 十二地支名：环外侧一圈，仅当前年支加粗高亮。 */
    private fun drawBranchLabels(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        val current = branches.indexOf(yearBranch).coerceAtLeast(0)
        val r = 418f * s
        branches.forEachIndexed { index, branch ->
            val a = rad(degAt(index, 12))
            val tx = cx + r * cos(a)
            val ty = cy + r * sin(a)
            val paint = if (index == current) boldPaint else textPaint
            paint.textSize = if (index == current) 40f * s else 34f * s
            paint.color = if (index == current) {
                c(AppColors.c(R.color.c_ed7b1f), AppColors.c(R.color.c_f0a05c))
            } else {
                c(AppColors.c(R.color.c_a6a6a6), AppColors.c(R.color.c_6e7176))
            }
            drawCentered(canvas, branch, tx, ty, paint)
        }
    }

    // ---------------------------------------------------------------- 中环

    /** 节气环：浅蓝整环 + 立春→当前节气唯一进度弧 + 当前节气徽记。 */
    private fun drawTermRing(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        val inner = 210f * s
        val outer = 270f * s
        val mid = (inner + outer) / 2f
        val band = outer - inner

        bandPaint.color = c(AppColors.c(R.color.c_eef3f8), AppColors.c(R.color.c_1e2126))
        bandPaint.strokeWidth = band
        canvas.drawCircle(cx, cy, mid, bandPaint)

        // 唯一年度进度弧：立春 45° 起，逆时针到当前节气
        val start = 45f
        var sweep = degAt(termIndex, 24) - start
        while (sweep < 0f) sweep += 360f
        drawProgressArc(
            canvas, cx, cy, mid, band,
            startDeg = start, sweepDeg = sweep,
            from = c(AppColors.c(R.color.c_e4eef7), AppColors.c(R.color.c_23303a)),
            to = c(AppColors.c(R.color.c_5c8fad), AppColors.c(R.color.c_7fa6c4))
        )

        // 二十四节气刻度：刻在环带上，落在进度弧里的用白色，其余用灰蓝
        for (i in 0 until 24) {
            val a = rad(degAt(i, 24))
            val isCur = i == termIndex
            val delta = ((degAt(i, 24) - start) % 360f + 360f) % 360f
            val onArc = delta <= sweep
            linePaint.color = when {
                isCur -> c(AppColors.c(R.color.c_5c8fad), AppColors.c(R.color.c_9bc0ff))
                onArc -> c(AppColors.c(R.color.c_ccffffff), AppColors.c(R.color.c_99e8f2fa))
                else -> c(AppColors.c(R.color.c_c6cfd8), AppColors.c(R.color.c_8c5f7285))
            }
            linePaint.strokeWidth = if (isCur) 2.2f * s else 1.1f * s
            val rIn = if (isCur) inner else inner + band * 0.32f
            val rOut = if (isCur) outer else outer - band * 0.32f
            canvas.drawLine(
                cx + rIn * cos(a), cy + rIn * sin(a),
                cx + rOut * cos(a), cy + rOut * sin(a),
                linePaint
            )
        }

        // 冬至：历法零点，画一枚空心小点
        run {
            val wa = rad(degAt(0, 24))
            val wr = (inner + outer) / 2f
            strokeCircle(
                canvas, cx + wr * cos(wa), cy + wr * sin(wa), 5f * s,
                c(AppColors.c(R.color.c_6e8fa3), AppColors.c(R.color.c_9bc0da)), 1.8f * s
            )
        }

        // 起点帽：立春 45°
        drawStartCap(canvas, s, cx, cy, start, mid)

        // 当前节气：统一当前徽记（外扩双圈 + 短引线）
        val a = rad(degAt(termIndex, 24))
        val bx = cx + mid * cos(a)
        val by = cy + mid * sin(a)
        currentRings(canvas, s, bx, by, 17f * s)
        fillCircle(canvas, bx, by, 13.5f * s, c(AppColors.c(R.color.c_ffffff), AppColors.c(R.color.c_2b3138)))
        strokeCircle(
            canvas, bx, by, 13.5f * s,
            c(AppColors.c(R.color.c_5c8fad), AppColors.c(R.color.c_8fb4ce)), 0.8f * s
        )
        // 短引线：从徽记指向外侧节气名
        linePaint.color = c(AppColors.c(R.color.c_9fb6c6), AppColors.c(R.color.c_5d7a8c))
        linePaint.strokeWidth = 0.8f * s
        canvas.drawLine(
            bx + 22f * s * cos(a), by + 22f * s * sin(a),
            bx + 40f * s * cos(a), by + 40f * s * sin(a),
            linePaint
        )
    }

    /** 节气名：只标当前及其前后各两个，其余交给刻度。 */
    private fun drawTermLabels(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        val r = 292f * s
        val shown = setOf(
            (termIndex + 22) % 24, (termIndex + 23) % 24,
            (termIndex + 1) % 24, (termIndex + 2) % 24
        )
        terms.forEachIndexed { index, term ->
            if (index !in shown) return@forEachIndexed
            val deg = degAt(index, 24)
            val a = rad(deg)
            // 与偏移日盘重叠的标签直接让位给刻度
            val discDist = 302f
            val dcx = cx + discDist * s * cos(rad(degAt(termIndex, 24)))
            val dcy = cy + discDist * s * sin(rad(degAt(termIndex, 24)))
            val covered = kotlin.math.hypot(
                (cx + 292f * s * cos(a)) - dcx,
                (cy + 292f * s * sin(a)) - dcy
            ) < 92f * s
            // 被日盘压住的标签不画字，由刻度与冬至圆点承担
            if (covered) return@forEachIndexed
            val rr = r
            val tx = cx + rr * cos(a)
            val ty = cy + rr * sin(a)
            textPaint.textSize = 23f * s
            textPaint.color = c(AppColors.c(R.color.c_8e9299), AppColors.c(R.color.c_6e7176))
            drawCentered(canvas, term, tx, ty, textPaint)
        }
    }

    /** 当前节气名：画在中环内缘，避免被偏移日盘遮住。 */
    private fun drawCurrentTermLabel(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        val a = rad(degAt(termIndex, 24))
        val r = 182f * s
        boldPaint.color = c(AppColors.c(R.color.c_0052d9), AppColors.c(R.color.c_9bc0ff))
        boldPaint.textSize = 27f * s
        drawCentered(canvas, terms[termIndex], cx + r * cos(a), cy + r * sin(a), boldPaint)
    }

    // ---------------------------------------------------------- 偏移农历日盘

    /** 偏移农历日盘：跟随当前节气方向，含农历日环、月相与外缘月相小弧。 */
    private fun drawLunarDisc(
        canvas: Canvas, s: Float, cx: Float, cy: Float, angle: Float
    ) {
        val dist = 302f * s
        val dx = cx + dist * cos(angle)
        val dy = cy + dist * sin(angle)
        val rDisc = 68f * s

        fillCircle(canvas, dx, dy, rDisc, c(AppColors.c(R.color.c_f3f8fd), AppColors.c(R.color.c_212830)))
        fillCircle(canvas, dx, dy, rDisc - 6f * s, c(AppColors.c(R.color.c_fbfdff), AppColors.c(R.color.c_262e37)))
        strokeCircle(
            canvas, dx, dy, rDisc,
            c(AppColors.c(R.color.c_dce7f0), AppColors.c(R.color.c_3a4550)), 0.8f * s
        )

        // 外缘月相/农历月小弧：0° 朔 → 当前相位
        val phase = (lunarDay - 1) / 29.5f * 360f
        arcLine(
            canvas, dx, dy, rDisc - 3f * s,
            strokeWidth = 2.6f * s,
            startDeg = 0f, sweepDeg = phase,
            color = c(AppColors.c(R.color.c_9bb9cf), AppColors.c(R.color.c_5d7a8c))
        )

        // 农历日数字环（隔日一枚，当前日加粗）
        val lunarAngle = (lunarDay - 1) * (360f / 30f)
        for (k in 0 until 10) {
            val day = ((lunarDay - 1 + 3 * k) % 30) + 1
            val aFloat = rad(lunarAngle + k * (360f / 30f) * 3f)
            val isCurrent = day == lunarDay
            val paint = if (isCurrent) boldPaint else textPaint
            paint.textSize = if (isCurrent) 12f * s else 9f * s
            paint.color = if (isCurrent) {
                c(AppColors.c(R.color.c_2f4a5e), AppColors.c(R.color.c_dce8f2))
            } else {
                c(AppColors.c(R.color.c_8c99a3), AppColors.c(R.color.c_8a8f96))
            }
            drawCentered(
                canvas, lunarNames[day - 1],
                dx + 50f * s * cos(aFloat), dy + 50f * s * sin(aFloat), paint
            )
        }

        drawMoonPhase(canvas, s, dx, dy)

        if (leapMonth) {
            fillCircle(
                canvas, dx, dy - rDisc - 10f * s, 10f * s,
                c(AppColors.c(R.color.c_b2955d), AppColors.c(R.color.c_c9a227))
            )
            textPaint.color = c(AppColors.c(R.color.c_fffbf2), AppColors.c(R.color.c_1b1c1e))
            textPaint.textSize = 11f * s
            drawCentered(canvas, "闰", dx, dy - rDisc - 10f * s, textPaint)
        }
    }

    /** 月相图标：按农历日画朔→望→晦的盈亏。 */
    private fun drawMoonPhase(canvas: Canvas, s: Float, dx: Float, dy: Float) {
        val mr = 11.5f * s
        val my = dy + 2f * s
        val lit = c(AppColors.c(R.color.c_f2b43c), AppColors.c(R.color.c_e0b45a))
        val dark = c(AppColors.c(R.color.c_2a3743), AppColors.c(R.color.c_39424c))
        val discBg = c(AppColors.c(R.color.c_fbfdff), AppColors.c(R.color.c_262e37))

        fillCircle(canvas, dx, my, mr, dark)
        // 用抵消圆模拟月相盈亏
        val k = (lunarDay - 1) / 29.5f
        val offset = (1f - 2f * kotlin.math.abs(k - 0.5f)) * 2f * mr
        val cxOffset = if (k < 0.5f) dx - (mr - offset / 2f) else dx + (mr - offset / 2f)
        if (k < 0.06f || k > 0.94f) {
            // 朔：几乎不可见
        } else if (k in 0.44f..0.56f) {
            fillCircle(canvas, dx, my, mr, lit)
        } else {
            canvas.save()
            canvas.clipRect(dx - mr, my - mr, dx + mr, my + mr)
            fillCircle(canvas, dx, my, mr, lit)
            fillCircle(canvas, cxOffset, my, mr, discBg)
            canvas.restore()
        }
    }

    // ---------------------------------------------------------------- 中心

    /** 中心日盘：米黄底 + 太阳图标 + 日支徽记 + 微弧形逆时针箭头。 */
    private fun drawSun(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        fillCircle(canvas, cx, cy, 135f * s, c(AppColors.c(R.color.c_fff3e0), AppColors.c(R.color.c_2e2a22)))
        strokeCircle(
            canvas, cx, cy, 135f * s,
            c(AppColors.c(R.color.c_f0e2cb), AppColors.c(R.color.c_3c362b)), 0.8f * s
        )

        // 太阳：中心圆 + 十二道光芒
        val sunCx = cx
        val sunCy = cy - 16f * s
        val coreR = 44f * s
        linePaint.color = c(AppColors.c(R.color.c_e9a23b), AppColors.c(R.color.c_d9a455))
        linePaint.strokeWidth = 3.2f * s
        for (i in 0 until 12) {
            val a = rad(degAt(i, 12))
            val r1 = coreR + 12f * s
            val r2 = coreR + (if (i % 3 == 0) 34f else 24f) * s
            canvas.drawLine(
                sunCx + r1 * cos(a), sunCy + r1 * sin(a),
                sunCx + r2 * cos(a), sunCy + r2 * sin(a),
                linePaint
            )
        }
        fillCircle(canvas, sunCx, sunCy, coreR, c(AppColors.c(R.color.c_f7c463), AppColors.c(R.color.c_e7b45f)))
        fillCircle(canvas, sunCx, sunCy, coreR - 9f * s, c(AppColors.c(R.color.c_f9d183), AppColors.c(R.color.c_f0c674)))

        // 日支小徽记（全图唯一一处显示日支）
        val bx = cx
        val by = cy + 68f * s
        fillCircle(canvas, bx, by, 26f * s, c(AppColors.c(R.color.c_fffbf3), AppColors.c(R.color.c_3a3428)))
        strokeCircle(
            canvas, bx, by, 26f * s,
            c(AppColors.c(R.color.c_e2cfa9), AppColors.c(R.color.c_6a5e42)), 0.8f * s
        )
        boldPaint.color = c(AppColors.c(R.color.c_5c4526), AppColors.c(R.color.c_e6d3a8))
        boldPaint.textSize = 25f * s
        drawCentered(canvas, dayBranch, bx, by, boldPaint)

        // 微弧形逆时针箭头：约 30°，位于盘底
        val ar = 112f * s
        linePaint.color = c(AppColors.c(R.color.c_c9a46a), AppColors.c(R.color.c_b79a5f))
        linePaint.strokeWidth = 2f * s
        oval.set(cx - ar, cy - ar, cx + ar, cy + ar)
        arcPath.reset()
        arcPath.addArc(oval, 118f, 34f)
        canvas.drawPath(arcPath, linePaint)
        val tipA = Math.toRadians(152.0).toFloat()
        val tx = cx + ar * cos(tipA)
        val ty = cy + ar * sin(tipA)
        triPath.reset()
        triPath.moveTo(tx, ty)
        triPath.lineTo(tx + 7f * s, ty + 9f * s)
        triPath.lineTo(tx - 6f * s, ty + 10f * s)
        triPath.close()
        fillPaint.color = c(AppColors.c(R.color.c_c9a46a), AppColors.c(R.color.c_b79a5f))
        canvas.drawPath(triPath, fillPaint)
    }

    // -------------------------------------------------------------- 公共零件

    /** 统一起点帽：指向逆时针方向的小三角，压在环中线上。 */
    private fun drawStartCap(
        canvas: Canvas, s: Float, cx: Float, cy: Float, deg: Float, radius: Float
    ) {
        val a = rad(deg)
        val x = cx + radius * cos(a)
        val y = cy + radius * sin(a)
        // 切向（逆时针）单位向量
        val tx = sin(a)
        val ty = -cos(a)
        // 径向单位向量
        val nx = cos(a)
        val ny = sin(a)
        val size = 9f * s
        triPath.reset()
        triPath.moveTo(x + tx * size, y + ty * size)
        triPath.lineTo(
            x - tx * size + nx * size * 0.72f,
            y - ty * size + ny * size * 0.72f
        )
        triPath.lineTo(
            x - tx * size - nx * size * 0.72f,
            y - ty * size - ny * size * 0.72f
        )
        triPath.close()
        fillPaint.color = c(AppColors.c(R.color.c_4a6275), AppColors.c(R.color.c_8fa9bd))
        canvas.drawPath(triPath, fillPaint)
    }

    /** 统一当前徽记：外扩双圈。 */
    private fun currentRings(canvas: Canvas, s: Float, x: Float, y: Float, r: Float) {
        strokeCircle(canvas, x, y, r + 7f * s, c(AppColors.c(R.color.c_339a7b3f), AppColors.c(R.color.c_33e0c58a)), 1.1f * s)
        strokeCircle(canvas, x, y, r + 13f * s, c(AppColors.c(R.color.c_1f9a7b3f), AppColors.c(R.color.c_1fe0c58a)), 0.9f * s)
    }

    /** 逆时针进度弧：startDeg 起，sweepDeg 为正表示逆时针推进。 */
    private fun drawProgressArc(
        canvas: Canvas, cx: Float, cy: Float, radius: Float, strokeWidth: Float,
        startDeg: Float, sweepDeg: Float, from: Int, to: Int
    ) {
        if (sweepDeg <= 0.01f) return
        val steps = 72
        val step = sweepDeg / steps
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        bandPaint.strokeWidth = strokeWidth
        for (i in 0 until steps) {
            val t = (i + 0.5f) / steps
            bandPaint.color = ColorUtils.blendARGB(from, to, t)
            arcPath.reset()
            arcPath.addArc(oval, -90f - startDeg - i * step, -step * 1.04f)
            canvas.drawPath(arcPath, bandPaint)
        }
    }

    private fun arcLine(
        canvas: Canvas, cx: Float, cy: Float, radius: Float,
        strokeWidth: Float, startDeg: Float, sweepDeg: Float, color: Int
    ) {
        if (sweepDeg <= 0.01f) return
        linePaint.color = color
        linePaint.strokeWidth = strokeWidth
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        arcPath.reset()
        arcPath.addArc(oval, -90f - startDeg, -sweepDeg)
        canvas.drawPath(arcPath, linePaint)
    }
}