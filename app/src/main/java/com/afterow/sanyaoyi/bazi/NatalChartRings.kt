package com.afterow.sanyaoyi.bazi

import android.graphics.Canvas
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * 天体图外圈：流年地支环、地支名、二十四节气刻度与节气名。
 *
 * 从 [NatalChartView] 拆出。这一层只依赖「角度 → 坐标」与几个复用画笔，
 * 与内圈的月相、太阳绘制互不依赖；放在一起会让 onDraw 家族继续膨胀。
 */

    internal fun NatalChartView.drawYearRing(canvas: Canvas, s: Float, cx: Float, cy: Float) {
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
    internal fun NatalChartView.drawBranchLabels(canvas: Canvas, s: Float, cx: Float, cy: Float) {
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
    internal fun NatalChartView.drawTermRing(canvas: Canvas, s: Float, cx: Float, cy: Float) {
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
    internal fun NatalChartView.drawTermLabels(canvas: Canvas, s: Float, cx: Float, cy: Float) {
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
    internal fun NatalChartView.drawCurrentTermLabel(canvas: Canvas, s: Float, cx: Float, cy: Float) {
        val a = rad(degAt(termIndex, 24))
        val r = 182f * s
        boldPaint.color = c(AppColors.c(R.color.c_0052d9), AppColors.c(R.color.c_9bc0ff))
        boldPaint.textSize = 27f * s
        drawCentered(canvas, terms[termIndex], cx + r * cos(a), cy + r * sin(a), boldPaint)
    }

    // ---------------------------------------------------------- 偏移农历日盘

    /** 偏移农历日盘：跟随当前节气方向，含农历日环、月相与外缘月相小弧。 */
