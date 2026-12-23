package com.afterow.sanyaoyi.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.ColorUtils
import com.afterow.sanyaoyi.paipan.PaipanDemo
import com.afterow.sanyaoyi.paipan.PaipanDemoBuilder
import com.afterow.sanyaoyi.utils.GuaInfo

/**
 * 排盘过程示意的舞台：三个体系的盘面全部用 Canvas 画出来。
 *
 * 只认 (system, step, demo) 三个输入，切换步骤时用一条 0→1 的进度做过渡：
 * 爻由合到裂、宫格由空到填、整块由淡到实。所有坐标按控件宽高等比换算，
 * 因此同一份绘制代码在手机窄屏与大屏上都成立。
 */
class PaipanStageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // ---- 调色板（由宿主按主题注入） ----
    var ink: Int = Color.BLACK
    var ink2: Int = Color.DKGRAY
    var ink3: Int = Color.GRAY
    var line: Int = Color.LTGRAY
    var ni: Int = Color.RED
    var shun: Int = Color.GREEN
    var card: Int = Color.WHITE
    var accent: Int = Color.BLACK

    private val d = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity

    private fun dp(v: Float) = v * d

    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.SERIF
        textAlign = Paint.Align.LEFT
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tmpRect = RectF()

    private var demo: PaipanDemo? = null
    private var system = 0
    private var step = 0

    /** 当前过渡进度 0..1 */
    private var progress = 1f

    /** 三爻页第 3 步：变卦从本卦形态变形到变卦形态的进度 */
    private var flipFrom = 0f
    private var flipTo = 0f
    private var animator: ValueAnimator? = null

    fun setDemo(value: PaipanDemo) {
        demo = value
        system = value.system
        invalidate()
    }

    /**
     * 切到某一步。
     * @param animate 是否演出过渡；首次进入传 false，直接落定
     */
    fun setStep(value: Int, animate: Boolean) {
        val target = if (value >= 2) 1f else 0f
        step = value
        animator?.cancel()
        if (!animate) {
            flipFrom = target
            flipTo = target
            progress = 1f
            invalidate()
            return
        }
        flipFrom = flipTo
        flipTo = target
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
        }.also { it.start() }
    }

    private fun flip(): Float = flipFrom + (flipTo - flipFrom) * progress

    /** 累积的入场透明度：新出现的元素跟着进度淡入 */
    private fun appear(): Float = 0.15f + 0.85f * progress

    /**
     * 分序出场：把 0→1 的过渡切成若干份，第 [order] 个元素在自己的窗口里落定。
     * 用来做「一格一格装、一爻一爻叠」，末尾五行只留给收尾。
     */
    private fun seq(order: Int, count: Int): Float {
        if (count <= 1) return progress
        val window = 0.42f
        val span = 1f - window
        val start = span * order / (count - 1).toFloat()
        return ((progress - start) / window).coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        val d0 = demo ?: return
        // 整块内容随过渡轻微上抬，换步时有「落定」的方向感
        canvas.save()
        canvas.translate(0f, (1f - progress) * dp(7f))
        when (system) {
            0 -> drawSan(canvas, d0)
            1 -> drawJiu(canvas, d0)
            else -> drawXiao(canvas, d0)
        }
        canvas.restore()
    }

    // region 基础笔法

    private fun text(
        canvas: Canvas, s: String, x: Float, baseline: Float,
        sizeSp: Float, color: Int, align: Paint.Align = Paint.Align.LEFT,
        alpha: Float = 1f, bold: Boolean = false
    ) {
        text.textSize = sizeSp * sp
        text.color = color
        text.textAlign = align
        text.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        text.isFakeBoldText = bold
        canvas.drawText(s, x, baseline, text)
    }

    private fun textWidth(s: String, sizeSp: Float): Float {
        text.textSize = sizeSp * sp
        return text.measureText(s)
    }

    /** 一爻：阳为一段整画，阴为两段；[gapRatio] 控制中缝宽度（0 即合为阳） */
    private fun yao(
        canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float,
        yang: Boolean, color: Int, alpha: Float = 1f, gapRatio: Float = 0.18f
    ) {
        linePaint.color = color
        linePaint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        if (yang) {
            tmpRect.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
            canvas.drawRect(tmpRect, linePaint)
        } else {
            val gap = w * gapRatio
            val seg = (w - gap) / 2
            tmpRect.set(cx - w / 2, cy - h / 2, cx - w / 2 + seg, cy + h / 2)
            canvas.drawRect(tmpRect, linePaint)
            tmpRect.set(cx + w / 2 - seg, cy - h / 2, cx + w / 2, cy + h / 2)
            canvas.drawRect(tmpRect, linePaint)
        }
    }

    /** 三爻或六爻：lines 自下而上，画时上爻在上 */
    private fun gua(
        canvas: Canvas, cx: Float, top: Float, w: Float, lineH: Float, gapH: Float,
        lines: List<Int>, movingIndex: Int = -1, alpha: Float = 1f,
        gapOverride: Map<Int, Float> = emptyMap(),
        lineAlpha: ((Int) -> Float)? = null
    ) {
        val n = lines.size
        lines.indices.reversed().forEach { idx ->
            val row = n - 1 - idx
            val cy = top + row * (lineH + gapH) + lineH / 2
            val isMoving = movingIndex >= 0 && idx == movingIndex
            val ratio = gapOverride[idx] ?: if (lines[idx] == 1) 0f else 0.18f
            val la = alpha * (lineAlpha?.invoke(idx) ?: 1f)
            if (la > 0.01f) {
                yao(
                    canvas, cx, cy, w, lineH, ratio <= 0.01f, if (isMoving) ni else ink,
                    la, if (ratio <= 0.01f) 0f else ratio
                )
            }
        }
    }

    private fun guaHeight(count: Int, lineH: Float, gapH: Float): Float =
        count * lineH + (count - 1) * gapH

    /** 网格线：比分隔线更淡，只做结构提示 */
    private fun gridLine(): Int = ColorUtils.setAlphaComponent(line, 110)

    private fun box(canvas: Canvas, rect: RectF, fill: Int, stroke: Int, alpha: Float = 1f) {
        if (Color.alpha(fill) > 0) {
            fillPaint.color = fill
            fillPaint.alpha = (Color.alpha(fill) * alpha.coerceIn(0f, 1f)).toInt()
            canvas.drawRect(rect, fillPaint)
        }
        if (Color.alpha(stroke) > 0) {
            strokePaint.color = stroke
            strokePaint.alpha = (Color.alpha(stroke) * alpha.coerceIn(0f, 1f)).toInt()
            canvas.drawRect(rect, strokePaint)
        }
    }

    // endregion

    // region 三爻

    private fun drawSan(canvas: Canvas, d0: PaipanDemo) {
        val s = d0.san ?: return
        when (step) {
            0 -> drawSanNumbers(canvas, d0)
            1 -> drawSanGua(canvas, s.ben, s.lines, -1, showCaption = true)
            2 -> drawSanBianPair(canvas, d0)
            3 -> drawSanHu(canvas, d0)
            else -> drawSanGong(canvas, d0)
        }
    }

    /** 第 1 步：三数逐爻判定 */
    private fun drawSanNumbers(canvas: Canvas, d0: PaipanDemo) {
        val w = width.toFloat()
        val rowH = ((height - dp(32f)) / 3f).coerceAtMost(dp(74f))
        val top = (height - rowH * 3) / 2f
        val x0 = dp(14f)
        d0.x.forEachIndexed { i, n ->
            val cy = top + i * rowH
            val ap = seq(i, 3)
            if (ap <= 0f) return@forEachIndexed
            val alpha = 0.2f + 0.8f * ap
            val shift = (1f - ap) * dp(6f)
            val r = RectF(x0, cy + dp(3f) + shift, w - x0, cy + rowH - dp(3f) + shift)
            box(canvas, r, card, gridLine(), alpha)
            // 左侧数：大字 + 细色竖线，替代方框
            text(canvas, n.toString(), x0 + dp(18f), cy + rowH / 2 + dp(9f) + shift, 24f, ink, alpha = alpha)
            fillPaint.color = accent
            fillPaint.alpha = (120 * alpha).toInt()
            canvas.drawRect(x0 + dp(48f), cy + dp(16f) + shift, x0 + dp(49f), cy + rowH - dp(16f) + shift, fillPaint)
            val pos = listOf("初爻", "二爻", "三爻")[i]
            text(canvas, "$pos　数 $n", x0 + dp(60f), cy + rowH / 2 - dp(2f) + shift, 13f, ink2, alpha = alpha)
            text(
                canvas, "$n 除 2 余 ${n % 2} → ${if (n % 2 == 1) "阳 1" else "阴 0"}",
                x0 + dp(60f), cy + rowH / 2 + dp(16f) + shift, 10.5f, ink3, alpha = alpha
            )
            // 右侧徽标：淡主题底 + 主题字，去掉描边框
            val tag = if (n % 2 == 1) "阳 1" else "阴 0"
            val tw = textWidth(tag, 10f) + dp(16f)
            val th = dp(21f)
            val pill = RectF(w - x0 - tw, cy + rowH / 2 - th / 2 + shift, w - x0, cy + rowH / 2 + th / 2 + shift)
            fillPaint.color = accent
            fillPaint.alpha = (24 * alpha).toInt()
            canvas.drawRoundRect(pill, th / 2, th / 2, fillPaint)
            text(canvas, tag, pill.centerX(), pill.centerY() + dp(3.5f), 10f, accent, Paint.Align.CENTER, alpha)
        }
    }

    /** 第 2 步：本卦三爻 + 逐爻标注 */
    private fun drawSanGua(
        canvas: Canvas, ben: GuaInfo, lines: List<Int>, movingIndex: Int,
        showCaption: Boolean, cx: Float = width / 2f, topOffset: Float = 0f, alpha: Float = 1f
    ) {
        val w = dp(132f)
        val lineH = dp(8f)
        val gapH = dp(16f)
        val total = guaHeight(3, lineH, gapH)
        val top = (height - total) / 2f - dp(14f) + topOffset
        gua(canvas, cx - dp(34f), top, w, lineH, gapH, lines, movingIndex, alpha,
            lineAlpha = { idx -> seq(idx, 3) })
        lines.indices.reversed().forEach { idx ->
            val row = 2 - idx
            val cy = top + row * (lineH + gapH) + lineH / 2
            val name = listOf("初爻", "二爻", "三爻")[idx]
            text(
                canvas, "$name　${if (lines[idx] == 1) "阳 1" else "阴 0"}",
                cx + dp(44f), cy + dp(4f), 10.5f, ink3, alpha = alpha
            )
        }
        if (showCaption) {
            text(
                canvas, "本卦　${ben.name}（${PaipanDemoBuilder.nature(ben)}）",
                cx, top + total + dp(34f), 12.5f, ink, Paint.Align.CENTER, alpha
            )
        }
    }

    /** 第 3 步：本卦与变卦并排，动爻那条在过渡中裂开／合上 */
    private fun drawSanBianPair(canvas: Canvas, d0: PaipanDemo) {
        val s = d0.san ?: return
        val lineH = dp(8f)
        val gapH = dp(16f)
        val w = dp(104f)
        val total = guaHeight(3, lineH, gapH)
        val top = (height - total) / 2f - dp(16f)
        val leftCx = width * 0.28f
        val rightCx = width * 0.72f
        val f = flip()

        gua(canvas, leftCx, top, w, lineH, gapH, s.lines, s.moving - 1)
        // 变卦：动爻那一条的中缝按 flip 从本卦形态插值到变卦形态
        val override = HashMap<Int, Float>()
        val idx = s.moving - 1
        val from = if (s.lines[idx] == 1) 0f else 0.18f
        val to = if (s.bianLines[idx] == 1) 0f else 0.18f
        val mix = from + (to - from) * f
        override[idx] = if (mix <= 0.02f) 0f else mix
        gua(canvas, rightCx, top, w, lineH, gapH, s.bianLines, s.moving - 1, gapOverride = override)

        text(canvas, "第 ${s.moving} 爻动", width / 2f, top + total / 2f, 9.5f, ink3, Paint.Align.CENTER)
        text(
            canvas, "本卦　${s.ben.name}（${PaipanDemoBuilder.nature(s.ben)}）",
            leftCx, top + total + dp(30f), 11f, ink, Paint.Align.CENTER
        )
        text(
            canvas, "变卦　${s.bian.name}（${PaipanDemoBuilder.nature(s.bian)}）",
            rightCx, top + total + dp(30f), 11f, ink, Paint.Align.CENTER
        )
    }

    /** 第 4 步：六爻 + 两互卦 */
    private fun drawSanHu(canvas: Canvas, d0: PaipanDemo) {
        val s = d0.san ?: return
        val lineH = dp(6f)
        val gapH = dp(10f)
        val w = dp(92f)
        val total = guaHeight(6, lineH, gapH)
        val top = (height - total) / 2f - dp(10f)
        val cx = width * 0.36f
        gua(canvas, cx, top, w, lineH, gapH, s.six, lineAlpha = { idx -> seq(idx, 6) })
        text(canvas, "六爻　变在下 · 本在上", cx, top + total + dp(26f), 9.5f, ink3, Paint.Align.CENTER)

        val sx = width * 0.73f
        val sw = dp(48f)
        val sh = dp(4.5f)
        val sg = dp(6f)
        val th = guaHeight(3, sh, sg)
        // 互本对齐六爻上半（本卦），互变对齐下半（变卦）
        val y1 = top + total * 0.25f - th / 2f
        gua(canvas, sx, y1, sw, sh, sg, s.huBen.lines, alpha = seq(3, 5))
        text(canvas, "互本 ${s.huBen.name}", sx + dp(38f), y1 + th / 2f + dp(4f), 10.5f, ink2)
        val y2 = top + total * 0.75f - th / 2f
        gua(canvas, sx, y2, sw, sh, sg, s.huBian.lines, alpha = seq(4, 5))
        text(canvas, "互变 ${s.huBian.name}", sx + dp(38f), y2 + th / 2f + dp(4f), 10.5f, ink2)
    }

    /** 第 5 步：十二宫 4×4 环形盘，按子→亥依次点亮，中央四格最后落定 */
    private fun drawSanGong(canvas: Canvas, d0: PaipanDemo) {
        val s = d0.san ?: return
        val grid = listOf(
            arrayOf("巳", "午", "未", "申"),
            arrayOf("辰", "", "", "酉"),
            arrayOf("卯", "", "", "戌"),
            arrayOf("寅", "丑", "子", "亥")
        )
        val zhiOrder = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
        val pad = dp(10f)
        val gap = dp(6f)
        val cellW = (width - pad * 2 - gap * 3) / 4f
        val cellH = (height - pad * 2 - gap * 3) / 4f
        val alpha = appear()

        for (r in 0..3) {
            for (c in 0..3) {
                val zhi = grid[r][c]
                if (zhi.isEmpty()) continue
                val left = pad + c * (cellW + gap)
                val top = pad + r * (cellH + gap)
                val ap = seq(zhiOrder.indexOf(zhi), 13)
                if (ap <= 0f) continue
                val a = alpha * (0.25f + 0.75f * ap)
                box(canvas, RectF(left, top, left + cellW, top + cellH), card, gridLine(), a)
                val full = s.gongFull[zhiOrder.indexOf(zhi)]
                val name = PaipanDemoBuilder.shortName(full)
                text(
                    canvas, name, left + cellW / 2f, top + cellH / 2f + dp(4f),
                    if (name.length > 1) 12f else 13.5f, ink, Paint.Align.CENTER, a
                )
                text(
                    canvas, zhi, left + cellW / 2f, top + cellH - dp(7f),
                    8f, ink3, Paint.Align.CENTER, a * 0.9f
                )
            }
        }
        // 中央 2×2：淡主题底，与环格区分层次
        val cl = pad + cellW + gap
        val ct = pad + cellH + gap
        val cr = cl + cellW * 2 + gap
        val cb = ct + cellH * 2 + gap
        val ca = alpha * (0.25f + 0.75f * seq(12, 13))
        fillPaint.color = accent
        fillPaint.alpha = (14 * ca).toInt()
        canvas.drawRoundRect(RectF(cl, ct, cr, cb), dp(6f), dp(6f), fillPaint)
        val items = listOf(
            "本卦" to s.ben.name, "变卦" to s.bian.name,
            "互本" to s.huBen.name, "互变" to s.huBian.name
        )
        val colW = (cellW * 2 + gap) / 2f
        val rowH2 = (cellH * 2 + gap) / 2f
        items.forEachIndexed { i, (label, name) ->
            val cx = cl + (i % 2) * colW + colW / 2f
            val cy = ct + (i / 2) * rowH2 + rowH2 / 2f
            text(canvas, label, cx, cy - dp(4f), 8f, ink3, Paint.Align.CENTER, ca)
            text(canvas, name, cx, cy + dp(13f), 11f, ink, Paint.Align.CENTER, ca)
        }
    }

    // endregion

    // region 九爻

    private fun drawJiu(canvas: Canvas, d0: PaipanDemo) {
        val chart = d0.jiu ?: return
        val rowH = dp(25f)
        val groupH = dp(21f)
        val total = rowH * 9 + groupH * 3
        var y = (height - total) / 2f
        val left = dp(14f)
        val alpha = appear()

        // 位 9 在最上、位 1 在最下；出场也照这个次序，一行一行落下来
        for (i in 8 downTo 0) {
            val p = chart.positions[i]
            val order = 8 - i
            if (i == 8 || i == 5 || i == 2) {
                val label = when (i) {
                    8 -> "上卦 · 天　${chart.upper.name}（${PaipanDemoBuilder.nature(chart.upper)}）　位 7–9"
                    5 -> "中卦 · 人　${chart.middle.name}（${PaipanDemoBuilder.nature(chart.middle)}）　位 4–6"
                    else -> "下卦 · 地　${chart.lower.name}（${PaipanDemoBuilder.nature(chart.lower)}）　位 1–3"
                }
                val ga = alpha * (0.3f + 0.7f * seq(order, 9))
                text(canvas, label, left, y + groupH - dp(6f), 9.5f, ink3, alpha = ga)
                fillPaint.color = line
                fillPaint.alpha = (255 * ga * 0.9f).toInt()
                canvas.drawRect(left, y + groupH - dp(3f), width - left, y + groupH - dp(2.5f), fillPaint)
                y += groupH
            }
            val step1 = seq(order, 9)
            val ap = 0.18f + 0.82f * step1
            val shift = (1f - step1) * dp(5f)

            // 位次（9 · 上中）常驻，作为整盘的骨架
            text(
                canvas, PaipanDemoBuilder.ninePositionName(p.number), left,
                y + rowH / 2 + dp(3.5f) + shift, 9.5f, ink3, alpha = alpha * 0.9f
            )
            // 第 1 步：右端标出所属三才的经卦
            if (step == 0) {
                val seg = when (p.number) {
                    in 7..9 -> chart.upper
                    in 4..6 -> chart.middle
                    else -> chart.lower
                }
                text(
                    canvas, seg.name, width - left, y + rowH / 2 + dp(4f) + shift,
                    11f, ink3, Paint.Align.RIGHT, alpha * 0.85f
                )
            }
            // 第 2 步：叠爻——从上往下一行一行落定
            if (step >= 1) {
                yao(
                    canvas, width * 0.57f, y + rowH / 2 + shift, dp(48f),
                    dp(5.5f) * (0.4f + 0.6f * step1), p.line == 1, ink, ap
                )
            }
            // 第 3 步：配象
            if (step >= 2) {
                text(
                    canvas, PaipanDemoBuilder.nineImageName(p.number), left + dp(58f),
                    y + rowH / 2 + dp(4f) + shift, 12f, ink2, Paint.Align.LEFT,
                    alpha * seq(order, 9)
                )
            }
            // 第 4 步：定顺逆，主爻底纹同时亮
            if (step >= 3) {
                val ga = alpha * seq(order, 9)
                if (p.master) {
                    fillPaint.color = accent
                    fillPaint.alpha = (16 * ga).toInt()
                    canvas.drawRoundRect(
                        RectF(left - dp(6f), y + dp(1f), width - left + dp(6f), y + rowH - dp(1f)),
                        dp(4f), dp(4f), fillPaint
                    )
                }
                val sym = when {
                    p.master -> if (p.line == 1) "动" else "静"
                    p.resolved -> "⊕"
                    p.favorable -> "○"
                    else -> "╳"
                }
                val symColor = when {
                    p.master -> ink
                    p.resolved -> accent
                    p.favorable -> shun
                    else -> ni
                }
                text(
                    canvas, sym, width - left, y + rowH / 2 + dp(5f) + shift,
                    if (p.master) 10.5f else 13.5f, symColor, Paint.Align.RIGHT, ga
                )
            }
            fillPaint.color = line
            fillPaint.alpha = (255 * alpha * 0.45f).toInt()
            canvas.drawRect(left, y + rowH - dp(0.5f), width - left, y + rowH, fillPaint)
            y += rowH
        }
    }

    // endregion

    // region 小成图

    private val luoShuGrid = arrayOf(
        intArrayOf(4, 9, 2),
        intArrayOf(3, 5, 7),
        intArrayOf(8, 1, 6)
    )

    private fun drawXiao(canvas: Canvas, d0: PaipanDemo) {
        val x = d0.xiao ?: return
        when (step) {
            0 -> drawXiaoNumbers(canvas, d0)
            4 -> drawXiaoGuiCang(canvas, d0)
            else -> drawXiaoNine(canvas, d0)
        }
    }

    /** 第 1 步：四行天地数 */
    private fun drawXiaoNumbers(canvas: Canvas, d0: PaipanDemo) {
        val x = d0.xiao ?: return
        val rows = listOf(
            Triple("本上", x.benUpper, x.numbers[0]),
            Triple("本下", x.benLower, x.numbers[1]),
            Triple("之上", x.zhiUpper, x.numbers[2]),
            Triple("之下", x.zhiLower, x.numbers[3])
        )
        val rowH = dp(54f)
        val top = (height - rowH * 4) / 2f
        val alpha = appear()
        rows.forEachIndexed { i, (label, gua, num) ->
            val cy = top + i * rowH
            val ap = seq(i, 4)
            if (ap <= 0f) return@forEachIndexed
            val a = 0.2f + 0.8f * ap
            val shift = (1f - ap) * dp(6f)
            fillPaint.color = line
            fillPaint.alpha = (255 * a * 0.5f).toInt()
            canvas.drawRect(dp(14f), cy + rowH - dp(1f), width - dp(14f), cy + rowH - dp(0.5f), fillPaint)
            text(canvas, label, dp(14f), cy + rowH / 2 - dp(4f) + shift, 9f, ink3, alpha = a * 0.9f)
            text(canvas, "$num", dp(14f), cy + rowH / 2 + dp(15f) + shift, 15f, ink, alpha = a)
            gua(
                canvas, dp(96f), cy + rowH / 2 - guaHeight(3, dp(5f), dp(6f)) / 2 + shift,
                dp(50f), dp(5f), dp(6f), gua.lines, alpha = a
            )
            text(
                canvas, "${gua.name}（${PaipanDemoBuilder.nature(gua)}）",
                dp(146f), cy + rowH / 2 + dp(4f) + shift, 12.5f, ink2, alpha = a
            )
        }
    }

    /** 第 2/3/4/6 步：九宫地盘与天盘，格子按洛书次序逐个落定 */
    private fun drawXiaoNine(canvas: Canvas, d0: PaipanDemo) {
        val x = d0.xiao ?: return
        val chart = x.chart
        val pad = dp(10f)
        val gap = dp(5f)
        val cellW = (width - pad * 2 - gap * 2) / 3f
        val cellH = (height - pad * 2 - gap * 2) / 3f
        val alpha = appear()
        // 出场次序：中宫 → 四正 → 四隅，跟装盘顺序一致
        val orderOf = mapOf(5 to 0, 9 to 1, 1 to 2, 3 to 3, 7 to 4, 4 to 5, 2 to 6, 8 to 7, 6 to 8)

        for (r in 0..2) {
            for (c in 0..2) {
                val num = luoShuGrid[r][c]
                val palace = chart.palace(num) ?: continue
                val left = pad + c * (cellW + gap)
                val top = pad + r * (cellH + gap)
                val ap = seq(orderOf[num] ?: 0, 9)
                val a = alpha * (0.25f + 0.75f * ap)
                // 逐格微缩放落定，避免整盘一起跳出
                val k = 0.955f + 0.045f * ap
                canvas.save()
                canvas.scale(k, k, left + cellW / 2f, top + cellH / 2f)

                val isCenter = num == 5
                box(
                    canvas, RectF(left, top, left + cellW, top + cellH),
                    if (isCenter) ColorUtils.setAlphaComponent(accent, 14) else card,
                    if (isCenter) ColorUtils.setAlphaComponent(accent, 80) else gridLine(), a
                )

                val filled = when {
                    num == 5 -> step >= 4
                    num in intArrayOf(9, 1, 3, 7) -> step >= 2
                    else -> step >= 3
                }

                // 地盘卦名：未装天盘时居中大字，装好后缩到左上角做坐标
                val di = palace.diPan
                if (di != null) {
                    if (filled) {
                        text(
                            canvas, di, left + dp(7f), top + dp(15f),
                            8.5f, ink3, Paint.Align.LEFT, a * 0.85f
                        )
                    } else {
                        text(
                            canvas, di, left + cellW / 2f, top + cellH / 2f + dp(9f),
                            18f, ink3, Paint.Align.CENTER, a
                        )
                    }
                } else if (!filled) {
                    text(
                        canvas, "中宫", left + cellW / 2f, top + cellH / 2f + dp(6f),
                        14f, ink2, Paint.Align.CENTER, a * 0.9f
                    )
                }

                if (filled && palace.diPan != null) {
                    val ga = a * (0.3f + 0.7f * ap)
                    val gw = dp(40f)
                    val gh = dp(4.5f)
                    val gg = dp(5.5f)
                    val gTop = top + cellH * 0.30f - guaHeight(3, gh, gg) / 2
                    gua(canvas, left + cellW / 2f, gTop, gw, gh, gg, palace.tianPan.lines, alpha = ga)
                    text(
                        canvas, palace.tianPan.name, left + cellW / 2f,
                        gTop + guaHeight(3, gh, gg) + dp(15f),
                        11.5f, ink, Paint.Align.CENTER, ga
                    )
                    text(
                        canvas, palace.source, left + dp(7f), top + cellH - dp(7f),
                        8f, ink3, Paint.Align.LEFT, ga * 0.9f
                    )
                    if (step >= 5) {
                        palace.relation?.let { rel ->
                            val bad = rel.result in setOf("凶", "害", "悔", "吝")
                            text(
                                canvas, "${rel.match}·${rel.result}",
                                left + cellW - dp(7f), top + cellH - dp(7f),
                                8.5f, if (bad) ni else shun, Paint.Align.RIGHT, ga
                            )
                        }
                    }
                }
                // 中宫重卦
                if (isCenter && filled) {
                    val ga = a * (0.3f + 0.7f * ap)
                    val gh = dp(4f)
                    val gg = dp(4.5f)
                    val gTop = top + cellH * 0.30f - guaHeight(6, gh, gg) / 2
                    gua(canvas, left + cellW / 2f, gTop, dp(36f), gh, gg, chart.centerLines, alpha = ga)
                    text(
                        canvas, chart.centerHexName, left + cellW / 2f,
                        gTop + guaHeight(6, gh, gg) + dp(15f),
                        10f, ink, Paint.Align.CENTER, ga
                    )
                }
                // 洛书数角标
                text(
                    canvas, num.toString(), left + cellW - dp(7f), top + dp(13f),
                    8f, ink3, Paint.Align.RIGHT, a * 0.8f
                )
                canvas.restore()
            }
        }
    }

    /** 第 5 步：归藏演算 + 中宫重卦 */
    private fun drawXiaoGuiCang(canvas: Canvas, d0: PaipanDemo) {
        val x = d0.xiao ?: return
        val chart = x.chart
        val alpha = appear()
        val rows = listOf(
            "四正　${chart.palace(9)?.tianPan?.name}·${chart.palace(1)?.tianPan?.name}　${chart.palace(3)?.tianPan?.name}·${chart.palace(7)?.tianPan?.name}",
            "中宫上　${chart.centerUpper.name}（${PaipanDemoBuilder.nature(chart.centerUpper)}）",
            "四隅　${chart.palace(4)?.tianPan?.name}·${chart.palace(2)?.tianPan?.name}　${chart.palace(8)?.tianPan?.name}·${chart.palace(6)?.tianPan?.name}",
            "中宫下　${chart.centerLower.name}（${PaipanDemoBuilder.nature(chart.centerLower)}）",
            "中宫重卦　${chart.centerHexName}"
        )
        val rowH = dp(38f)
        val top = (height - rowH * rows.size) / 2f
        rows.forEachIndexed { i, s ->
            val ga = alpha * seq(i, 5)
            if (i == 4) {
                // 结论行：淡主题底 + 左侧细线，右边留给中宫六爻
                fillPaint.color = accent
                fillPaint.alpha = (13 * ga).toInt()
                canvas.drawRoundRect(
                    RectF(dp(8f), top + i * rowH + dp(5f), width - dp(76f), top + i * rowH + rowH - dp(5f)),
                    dp(4f), dp(4f), fillPaint
                )
                fillPaint.color = accent
                fillPaint.alpha = (200 * ga).toInt()
                canvas.drawRect(dp(8f), top + i * rowH + dp(10f), dp(9.5f), top + i * rowH + rowH - dp(10f), fillPaint)
                text(canvas, s, dp(16f), top + i * rowH + rowH / 2f + dp(4f), 12.5f, ink, alpha = ga)
            } else {
                text(
                    canvas, s, dp(16f), top + i * rowH + rowH / 2f + dp(4f),
                    if (i == 1 || i == 3) 11f else 11.5f,
                    if (i == 1 || i == 3) ink else ink2,
                    alpha = ga
                )
                fillPaint.color = line
                fillPaint.alpha = (255 * ga * 0.35f).toInt()
                canvas.drawRect(dp(16f), top + i * rowH + rowH - dp(6f), width - dp(76f), top + i * rowH + rowH - dp(5.5f), fillPaint)
            }
        }
        // 中宫六爻：贴着结论行右侧，与「水山蹇」同一行
        val gh = dp(4.5f)
        val gg = dp(5f)
        gua(
            canvas, width - dp(34f), top + rowH * 4 + rowH / 2f - guaHeight(6, gh, gg) / 2f,
            dp(38f), gh, gg, chart.centerLines, alpha = alpha * seq(4, 5)
        )
    }

    // endregion
}
