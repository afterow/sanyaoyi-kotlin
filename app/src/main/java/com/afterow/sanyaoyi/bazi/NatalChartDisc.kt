package com.afterow.sanyaoyi.bazi

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 天体图的偏移农历日盘：农历日环、月相、太阳与节气进度弧。
 *
 * 与 [NatalChartRings] 同属绘制层，但耦合农历日/月相状态，单独成文件便于定位。
 */

    internal fun NatalChartView.drawLunarDisc(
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
    internal fun NatalChartView.drawMoonPhase(canvas: Canvas, s: Float, dx: Float, dy: Float) {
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
    internal fun NatalChartView.drawSun(canvas: Canvas, s: Float, cx: Float, cy: Float) {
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
    internal fun NatalChartView.drawStartCap(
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
    internal fun NatalChartView.currentRings(canvas: Canvas, s: Float, x: Float, y: Float, r: Float) {
        strokeCircle(canvas, x, y, r + 7f * s, c(AppColors.c(R.color.c_339a7b3f), AppColors.c(R.color.c_33e0c58a)), 1.1f * s)
        strokeCircle(canvas, x, y, r + 13f * s, c(AppColors.c(R.color.c_1f9a7b3f), AppColors.c(R.color.c_1fe0c58a)), 0.9f * s)
    }

    /** 逆时针进度弧：startDeg 起，sweepDeg 为正表示逆时针推进。 */
    internal fun NatalChartView.drawProgressArc(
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

    internal fun NatalChartView.arcLine(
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
