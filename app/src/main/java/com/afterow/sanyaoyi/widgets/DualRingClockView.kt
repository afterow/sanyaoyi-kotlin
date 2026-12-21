package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import java.util.Locale

/**
 * 双环时钟。
 *
 * 与出生天体图同一套画法：外环走分钟（60 格刻度 + 分钟进度弧），
 * 内环走小时（12 格刻度 + 小时进度弧），全部自正上方起顺时针排布。
 */
class DualRingClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val minuteArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.2f * density
    }

    private val hourArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.4f * density
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val oval = RectF()

    private var hour = 0
    private var minute = 0

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "双环时钟"
        loadColors()
    }

    /** 颜色走 AppColors 按当前主题属性解析，六套主题均跟随 */
    private fun loadColors() {
        ringPaint.color = AppColors.c(R.color.clock_ring)
        tickPaint.color = AppColors.c(R.color.clock_tick)
        minuteArcPaint.color = AppColors.c(R.color.clock_arc)
        hourArcPaint.color = AppColors.c(R.color.clock_hour)
        dotPaint.color = AppColors.c(R.color.clock_dot)
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        loadColors()
    }

    /** 外部每分钟调用一次 */
    fun setTime(hourOfDay: Int, min: Int) {
        if (hour == hourOfDay && minute == min) return
        hour = hourOfDay
        minute = min
        contentDescription = "当前时间 ${hourOfDay} 点 ${String.format(Locale.CHINA, "%02d", min)} 分"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val outer = min(width, height) / 2f - 2f * density
        val inner = outer * 0.58f

        // 外环：分钟刻度
        canvas.drawCircle(cx, cy, outer, ringPaint)
        tickPaint.strokeWidth = 1.2f * density
        for (i in 0 until 12) {
            val angle = Math.toRadians(i * 30.0 - 90.0)
            val r1 = outer - 4.4f * density
            val r2 = outer - 0.6f * density
            canvas.drawLine(
                cx + (cos(angle) * r1).toFloat(), cy + (sin(angle) * r1).toFloat(),
                cx + (cos(angle) * r2).toFloat(), cy + (sin(angle) * r2).toFloat(),
                tickPaint
            )
        }

        // 分钟进度弧（外环内侧）
        val minuteSweep = (minute + 0f) / 60f * 360f
        if (minuteSweep > 1f) {
            oval.set(cx - outer + 5.2f * density, cy - outer + 5.2f * density,
                cx + outer - 5.2f * density, cy + outer - 5.2f * density)
            canvas.drawArc(oval, -90f, minuteSweep, false, minuteArcPaint)
        }

        // 内环：小时刻度
        canvas.drawCircle(cx, cy, inner, ringPaint)
        tickPaint.strokeWidth = 1.2f * density
        for (i in 0 until 4) {
            val angle = Math.toRadians(i * 90.0 - 90.0)
            val r1 = inner - 3.4f * density
            val r2 = inner - 0.5f * density
            canvas.drawLine(
                cx + (cos(angle) * r1).toFloat(), cy + (sin(angle) * r1).toFloat(),
                cx + (cos(angle) * r2).toFloat(), cy + (sin(angle) * r2).toFloat(),
                tickPaint
            )
        }

        // 小时进度弧（内环内侧）
        val hourSweep = ((hour % 12) + minute / 60f) / 12f * 360f
        if (hourSweep > 1f) {
            oval.set(cx - inner + 4.4f * density, cy - inner + 4.4f * density,
                cx + inner - 4.4f * density, cy + inner - 4.4f * density)
            canvas.drawArc(oval, -90f, hourSweep, false, hourArcPaint)
        }

        // 中心点
        canvas.drawCircle(cx, cy, 1.7f * density, dotPaint)
    }
}