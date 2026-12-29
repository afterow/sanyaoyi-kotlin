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
import com.afterow.sanyaoyi.data.GuaGlyphPrefs
import com.afterow.sanyaoyi.paipan.PaipanDemo
import com.afterow.sanyaoyi.paipan.PaipanDemoBuilder
import com.afterow.sanyaoyi.utils.BaguaSymbol
import com.afterow.sanyaoyi.utils.GuaElementColor
import com.afterow.sanyaoyi.utils.GuaInfo
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import kotlin.math.max
import kotlin.math.min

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
    var surface: Int = Color.WHITE

    private val d = resources.displayMetrics.density
    private val sp = d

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

    /** 切步方向：1 前进、-1 后退，决定内容从哪一侧落定 */
    private var direction = 1

    /** 动爻呼吸脉冲 0..1，只在允许动效时循环 */
    private var pulse = 0f
    private var pulseAnimator: ValueAnimator? = null

    /** 页眉 / 页脚高度：把舞台变成有版框的推演页，而不是漂浮在白卡片里的内容 */
    private fun headerH() = dp(34f)
    private fun footerH() = dp(24f)
    private fun contentH() = (height - headerH() - footerH()).coerceAtLeast(dp(120f))

    fun setDemo(value: PaipanDemo) {
        demo = value
        system = value.system
        invalidate()
    }

    /**
     * 切到某一步。
     * @param animate 是否演出过渡；首次进入传 false，直接落定
     * @param dir 1 前进、-1 后退
     */
    fun setStep(value: Int, animate: Boolean, dir: Int = 1) {
        val target = if (value >= 2) 1f else 0f
        step = value
        direction = dir
        animator?.cancel()
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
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
            duration = 340
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
        }.also { it.start() }
        startPulse()
    }

    /** 重播当前步推演（用户主动触发，符合「该动才动」） */
    fun replay() {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            progress = 1f
            invalidate()
            return
        }
        startPulse()
        animator?.cancel()
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460
            interpolator = DecelerateInterpolator(1.3f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
        }.also { it.start() }
    }

    private fun startPulse() {
        if (pulseAnimator != null || !ValueAnimator.areAnimatorsEnabled()) return
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                pulse = it.animatedValue as Float
                invalidate()
            }
        }.also { it.start() }
    }

    override fun onDetachedFromWindow() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        animator?.cancel()
        super.onDetachedFromWindow()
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
        drawFrame(canvas, d0)
        drawHeader(canvas, d0)
        drawFooter(canvas)
        // 内容裁在页眉页脚之间，换步时按方向轻微落定
        canvas.save()
        canvas.clipRect(0f, headerH(), width.toFloat(), height - footerH())
        canvas.translate(0f, headerH() + direction * (1f - progress) * dp(8f))
        when (system) {
            0 -> drawSan(canvas, d0)
            1 -> drawJiu(canvas, d0)
            else -> drawXiao(canvas, d0)
        }
        canvas.restore()
    }

    /** 古籍版框：外细线 + 四角短折角，纯主题色，不引入装饰性花纹 */
    private fun drawFrame(canvas: Canvas, d0: PaipanDemo) {
        val inset = dp(6f)
        strokePaint.color = ColorUtils.setAlphaComponent(line, 115)
        strokePaint.alpha = 255
        strokePaint.strokeWidth = dp(0.8f)
        canvas.drawRect(inset, inset, width - inset, height - inset, strokePaint)

        val arm = dp(9f)
        strokePaint.color = ColorUtils.setAlphaComponent(accent, 120)
        strokePaint.strokeWidth = dp(1.4f)
        val corners = listOf(
            floatArrayOf(inset, inset + arm, inset, inset, inset + arm, inset),
            floatArrayOf(width - inset - arm, inset, width - inset, inset, width - inset, inset + arm),
            floatArrayOf(inset, height - inset - arm, inset, height - inset, inset + arm, height - inset),
            floatArrayOf(width - inset - arm, height - inset, width - inset, height - inset, width - inset, height - inset - arm)
        )
        corners.forEach { c ->
            canvas.drawLine(c[0], c[1], c[2], c[3], strokePaint)
            canvas.drawLine(c[2], c[3], c[4], c[5], strokePaint)
        }
    }

    private fun drawHeader(canvas: Canvas, d0: PaipanDemo) {
        val left = dp(16f)
        val right = width - dp(16f)
        val base = headerH() - dp(11f)
        // 卷首竖标：编辑式页眉的视觉锚点
        val markH = dp(13f)
        fillPaint.color = accent
        fillPaint.alpha = 220
        canvas.drawRect(left, base - markH * 0.78f, left + dp(2.2f), base + markH * 0.22f, fillPaint)
        val tx = left + dp(9f)
        val title = PaipanDemoBuilder.SYSTEM_TITLES[system]
        val stepName = d0.steps.getOrNull(step)?.name.orEmpty()
        text(canvas, title, tx, base, 10.5f, ink2, bold = true)
        val sep = "　·　"
        text(canvas, sep, tx + textWidth(title, 10.5f), base, 10.5f, ink3)
        text(
            canvas, stepName, tx + textWidth(title + sep, 10.5f), base,
            10.5f, accent, bold = true
        )
        text(
            canvas, "${step + 1} / ${d0.steps.size}", right, base,
            9.5f, ink3, Paint.Align.RIGHT
        )
        fillPaint.color = line
        fillPaint.alpha = 110
        canvas.drawRect(left, headerH() - dp(1f), right, headerH() - dp(0.5f), fillPaint)
    }

    private fun drawFooter(canvas: Canvas) {
        val legend = when (system) {
            0 -> "自下而上 · 初 → 二 → 三"
            1 -> "天 7–9 · 人 4–6 · 地 1–3"
            else -> "洛书 · 戴九履一 · 左三右七"
        }
        val base = height - footerH() + dp(13f)
        fillPaint.color = line
        fillPaint.alpha = 110
        canvas.drawRect(dp(16f), height - footerH(), width - dp(16f), height - footerH() + dp(0.5f), fillPaint)
        text(canvas, legend, dp(16f), base, 9f, ink3)
        text(canvas, "↻ 轻点重播", width - dp(16f), base, 9f, accent, Paint.Align.RIGHT)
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

    /** 一爻：阳为一段整画，阴为两段；[gapRatio] 控制中缝宽度（0 即合为阳），[grow] 控制从中心向两端生长 */
    private fun yao(
        canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float,
        yang: Boolean, color: Int, alpha: Float = 1f, gapRatio: Float = 0.18f,
        grow: Float = 1f
    ) {
        val g = grow.coerceIn(0f, 1f)
        if (g <= 0.01f) return
        linePaint.color = color
        linePaint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        if (yang) {
            val dw = w * g
            tmpRect.set(cx - dw / 2, cy - h / 2, cx + dw / 2, cy + h / 2)
            canvas.drawRect(tmpRect, linePaint)
        } else {
            val gap = w * gapRatio
            val seg = (w - gap) / 2 * g
            val leftCenter = cx - w / 2 + (w - gap) / 4
            val rightCenter = cx + w / 2 - (w - gap) / 4
            tmpRect.set(leftCenter - seg / 2, cy - h / 2, leftCenter + seg / 2, cy + h / 2)
            canvas.drawRect(tmpRect, linePaint)
            tmpRect.set(rightCenter - seg / 2, cy - h / 2, rightCenter + seg / 2, cy + h / 2)
            canvas.drawRect(tmpRect, linePaint)
        }
    }

    /** 九爻顺逆符号几何画法：○ 顺、╳ 逆、⊕ 可化、动/静 主。不依赖字体字形 */
    private enum class JiuGlyph { SHUN, NI, HUA, DONG, JING }

    private fun jiuGlyph(
        canvas: Canvas, glyph: JiuGlyph, color: Int,
        cx: Float, cy: Float, r: Float, alpha: Float = 1f
    ) {
        val a = (255 * alpha.coerceIn(0f, 1f)).toInt()
        strokePaint.color = color
        strokePaint.alpha = a
        strokePaint.strokeWidth = max(1f, r * 0.28f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        when (glyph) {
            JiuGlyph.SHUN -> canvas.drawCircle(cx, cy, r * 0.85f, strokePaint)
            JiuGlyph.HUA -> {
                canvas.drawCircle(cx, cy, r * 0.85f, strokePaint)
                val arm = r * 0.52f
                canvas.drawLine(cx - arm, cy, cx + arm, cy, strokePaint)
                canvas.drawLine(cx, cy - arm, cx, cy + arm, strokePaint)
            }
            JiuGlyph.NI -> {
                val arm = r * 0.62f
                canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, strokePaint)
                canvas.drawLine(cx - arm, cy + arm, cx + arm, cy - arm, strokePaint)
            }
            JiuGlyph.DONG, JiuGlyph.JING -> {
                strokePaint.strokeCap = Paint.Cap.BUTT
                text(
                    canvas, if (glyph == JiuGlyph.DONG) "动" else "静",
                    cx, cy + r * 0.48f, r * 1.5f / sp, color, Paint.Align.CENTER, alpha
                )
            }
        }
        strokePaint.strokeCap = Paint.Cap.BUTT
    }

    private fun jiuGlyphOf(p: NineYaoCalculator.Position): JiuGlyph = when {
        p.master -> if (p.line == 1) JiuGlyph.DONG else JiuGlyph.JING
        p.favorable -> JiuGlyph.SHUN
        p.resolved -> JiuGlyph.HUA
        else -> JiuGlyph.NI
    }

    private fun jiuColorOf(p: NineYaoCalculator.Position): Int = when {
        p.master -> ink
        p.resolved -> accent
        p.favorable -> shun
        else -> ni
    }

    /** 九爻语义图例条：顺 / 逆 / 可化 / 主，纵向列与九宫共用 */
    private fun jiuLegend(canvas: Canvas, top: Float, alpha: Float): Float {
        val h = dp(28f)
        val left = dp(14f)
        val r = dp(6f)
        val cy = top + h / 2f
        val rect = RectF(left, top, width - left, top + h)
        fillPaint.color = accent
        fillPaint.alpha = (10 * alpha).toInt()
        canvas.drawRoundRect(rect, dp(6f), dp(6f), fillPaint)
        strokePaint.color = ColorUtils.setAlphaComponent(accent, 55)
        strokePaint.alpha = (255 * alpha).toInt()
        strokePaint.strokeWidth = dp(0.8f)
        canvas.drawRoundRect(rect, dp(6f), dp(6f), strokePaint)

        val slot = (width - left * 2) / 4f
        val items = listOf(
            JiuGlyph.SHUN to ("顺" to shun),
            JiuGlyph.NI to ("逆" to ni),
            JiuGlyph.HUA to ("可化" to accent),
            JiuGlyph.DONG to ("主 · 动/静" to ink)
        )
        items.forEachIndexed { i, (glyph, pair) ->
            val cx = left + slot * i + dp(16f)
            jiuGlyph(canvas, glyph, pair.second, cx, cy, r, alpha)
            text(canvas, pair.first, cx + dp(11f), cy + dp(3.8f), 9.5f, ink2, alpha = alpha)
        }
        return h
    }

    /** 动爻呼吸光晕：一圈极淡朱砂色，提示「这一爻要变」 */
    private fun movingHalo(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float) {
        val a = 0.18f + 0.22f * pulse
        fillPaint.color = ni
        fillPaint.alpha = (48 * a).toInt()
        val pad = dp(5f)
        canvas.drawRoundRect(
            RectF(cx - w / 2 - pad, cy - h / 2 - pad, cx + w / 2 + pad, cy + h / 2 + pad),
            dp(5f), dp(5f), fillPaint
        )
    }

    /** 三爻或六爻：lines 自下而上，画时上爻在上 */
    private fun gua(
        canvas: Canvas, cx: Float, top: Float, w: Float, lineH: Float, gapH: Float,
        lines: List<Int>, movingIndex: Int = -1, alpha: Float = 1f,
        gapOverride: Map<Int, Float> = emptyMap(),
        lineAlpha: ((Int) -> Float)? = null,
        growBy: ((Int) -> Float)? = null,
        glowMoving: Boolean = false
    ) {
        val n = lines.size
        lines.indices.reversed().forEach { idx ->
            val row = n - 1 - idx
            val cy = top + row * (lineH + gapH) + lineH / 2
            val isMoving = movingIndex >= 0 && idx == movingIndex
            val ratio = gapOverride[idx] ?: if (lines[idx] == 1) 0f else 0.18f
            val la = alpha * (lineAlpha?.invoke(idx) ?: 1f)
            if (la > 0.01f) {
                if (isMoving && glowMoving) movingHalo(canvas, cx, cy, w, lineH)
                yao(
                    canvas, cx, cy, w, lineH, ratio <= 0.01f, if (isMoving) ni else ink,
                    la, if (ratio <= 0.01f) 0f else ratio, growBy?.invoke(idx) ?: 1f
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

    /** 第 1 步：三数逐爻判定——把「奇数→阳爻整画、偶数→阴爻断画」直接画出来 */
    private fun drawSanNumbers(canvas: Canvas, d0: PaipanDemo) {
        val w = width.toFloat()
        val h = contentH()
        val x0 = dp(14f)
        val alpha = appear()

        // 顶部阴阳图例：三数碰巧全阳时也看得到阴爻的样子
        val legendH = dp(38f)
        val legendTop = dp(10f)
        val legendRect = RectF(x0, legendTop, w - x0, legendTop + legendH)
        fillPaint.color = accent
        fillPaint.alpha = (12 * alpha).toInt()
        canvas.drawRoundRect(legendRect, dp(8f), dp(8f), fillPaint)
        strokePaint.color = ColorUtils.setAlphaComponent(accent, 60)
        strokePaint.strokeWidth = dp(0.8f)
        canvas.drawRoundRect(legendRect, dp(8f), dp(8f), strokePaint)
        val legendCy = legendTop + legendH / 2f
        text(canvas, "奇数", x0 + dp(14f), legendCy + dp(4f), 10.5f, ink3)
        yao(canvas, x0 + dp(78f), legendCy, dp(42f), dp(6f), true, ink, alpha)
        text(canvas, "阳爻", x0 + dp(106f), legendCy + dp(4f), 10.5f, ink2)
        fillPaint.color = line
        fillPaint.alpha = (200 * alpha).toInt()
        canvas.drawRect(x0 + dp(170f), legendTop + dp(9f), x0 + dp(170.6f), legendTop + legendH - dp(9f), fillPaint)
        text(canvas, "偶数", x0 + dp(184f), legendCy + dp(4f), 10.5f, ink3)
        yao(canvas, x0 + dp(248f), legendCy, dp(42f), dp(6f), false, ink, alpha, gapRatio = 0.22f)
        text(canvas, "阴爻", x0 + dp(276f), legendCy + dp(4f), 10.5f, ink2)

        // 三行：数 → 推导 → 对应爻象（整画／断画逐笔生长）
        val bodyTop = legendTop + legendH + dp(14f)
        val gap = dp(8f)
        // 可用高度先扣掉两处行间空隙再三等分，否则总高会超出可视区、第三行被页脚裁掉
        val rowH = ((h - bodyTop - dp(8f) - gap * 2) / 3f).coerceIn(dp(40f), dp(100f))
        val blockH = rowH * 3 + gap * 2
        val startY = bodyTop + ((h - dp(8f) - bodyTop - blockH).coerceAtLeast(0f)) / 2f
        val yaoCx = w - x0 - dp(54f)

        d0.x.forEachIndexed { i, n ->
            val cy = startY + i * (rowH + gap)
            val ap = seq(i, 3)
            if (ap <= 0f) return@forEachIndexed
            val rowAlpha = 0.2f + 0.8f * ap
            val shift = (1f - ap) * dp(7f)
            val r = RectF(x0, cy + shift, w - x0, cy + rowH + shift)
            box(canvas, r, ColorUtils.setAlphaComponent(accent, 6), ColorUtils.setAlphaComponent(line, 175), rowAlpha)
            // 左侧大字 + 主题色竖线
            text(canvas, n.toString(), x0 + dp(14f), cy + rowH / 2 + dp(10f) + shift, 28f, ink, alpha = rowAlpha, bold = true)
            fillPaint.color = accent
            fillPaint.alpha = (150 * rowAlpha).toInt()
            canvas.drawRect(x0 + dp(50f), cy + dp(14f) + shift, x0 + dp(52.5f), cy + rowH - dp(14f) + shift, fillPaint)
            val pos = listOf("初爻", "二爻", "三爻")[i]
            val yang = n % 2 == 1
            text(canvas, pos, x0 + dp(64f), cy + rowH / 2 - dp(3f) + shift, 13f, ink2, alpha = rowAlpha, bold = true)
            text(
                canvas, "$n 除 2 余 ${n % 2} → ${if (yang) "阳" else "阴"}",
                x0 + dp(64f), cy + rowH / 2 + dp(16f) + shift, 10.5f, ink3, alpha = rowAlpha
            )
            // 右侧真爻象：阳为整画，阴为断画，随本行进度展开
            yao(
                canvas, yaoCx, cy + rowH / 2 - dp(6f) + shift, dp(84f), dp(9f),
                yang, ink, rowAlpha, gapRatio = 0.22f, grow = ap
            )
            text(
                canvas, if (yang) "阳爻" else "阴爻", yaoCx,
                cy + rowH / 2 + dp(22f) + shift, 9.5f, accent, Paint.Align.CENTER, rowAlpha
            )
        }
    }

    /** 第 2 步：本卦三爻 + 逐爻标注 */
    private fun drawSanGua(
        canvas: Canvas, ben: GuaInfo, lines: List<Int>, movingIndex: Int,
        showCaption: Boolean, cx: Float = width / 2f, topOffset: Float = 0f, alpha: Float = 1f
    ) {
        val w = dp(172f)
        val lineH = dp(11f)
        val gapH = dp(20f)
        val total = guaHeight(3, lineH, gapH)
        val top = (contentH() - total) / 2f - dp(8f) + topOffset
        gua(canvas, cx - dp(48f), top, w, lineH, gapH, lines, movingIndex, alpha,
            lineAlpha = { idx -> seq(idx, 3) },
            growBy = { idx -> seq(idx, 3) },
            glowMoving = movingIndex >= 0)
        lines.indices.reversed().forEach { idx ->
            val row = 2 - idx
            val cy = top + row * (lineH + gapH) + lineH / 2
            val name = listOf("初爻", "二爻", "三爻")[idx]
            text(
                canvas, "$name　${if (lines[idx] == 1) "阳 1" else "阴 0"}",
                cx + dp(64f), cy + dp(4f), 11f, ink3, alpha = alpha
            )
        }
        if (showCaption) {
            text(
                canvas, "本卦　${ben.name}（${PaipanDemoBuilder.nature(ben)}）",
                cx, top + total + dp(44f), 17f, ink, Paint.Align.CENTER, alpha, bold = true
            )
        }
    }

    /** 第 3 步：本卦与变卦并排，动爻那条在过渡中裂开／合上 */
    private fun drawSanBianPair(canvas: Canvas, d0: PaipanDemo) {
        val s = d0.san ?: return
        val lineH = dp(10f)
        val gapH = dp(19f)
        val w = dp(112f)
        val total = guaHeight(3, lineH, gapH)
        val top = (contentH() - total) / 2f + dp(2f)
        // 两卦各自内收一点，中间给「→」和动爻标签留出气口，不再压在红爻上
        val leftCx = width * 0.26f
        val rightCx = width * 0.74f
        val f = flip()

        gua(canvas, leftCx, top, w, lineH, gapH, s.lines, s.moving - 1,
            growBy = { seq(it, 3) }, glowMoving = true)
        // 变卦：动爻那一条的中缝按 flip 从本卦形态插值到变卦形态
        val override = HashMap<Int, Float>()
        val idx = s.moving - 1
        val from = if (s.lines[idx] == 1) 0f else 0.18f
        val to = if (s.bianLines[idx] == 1) 0f else 0.18f
        val mix = from + (to - from) * f
        override[idx] = if (mix <= 0.02f) 0f else mix
        gua(canvas, rightCx, top, w, lineH, gapH, s.bianLines, s.moving - 1,
            gapOverride = override, growBy = { seq(it, 3) }, glowMoving = true)

        // 标签放到两卦上方居中，红爻那条只留「→」，两者不再叠字
        text(canvas, "第 ${s.moving} 爻动", width / 2f, top - dp(18f), 11f, ni, Paint.Align.CENTER, bold = true)
        text(canvas, "→", width / 2f, top + total / 2f + dp(4f), 13f, accent, Paint.Align.CENTER)
        text(
            canvas, "本卦　${s.ben.name}（${PaipanDemoBuilder.nature(s.ben)}）",
            leftCx, top + total + dp(40f), 12f, ink, Paint.Align.CENTER, bold = true
        )
        text(
            canvas, "变卦　${s.bian.name}（${PaipanDemoBuilder.nature(s.bian)}）",
            rightCx, top + total + dp(40f), 12f, ink, Paint.Align.CENTER, bold = true
        )
    }

    /** 第 4 步：六爻 + 两互卦 */
    private fun drawSanHu(canvas: Canvas, d0: PaipanDemo) {
        val s = d0.san ?: return
        val lineH = dp(7f)
        val gapH = dp(11f)
        val w = dp(104f)
        val total = guaHeight(6, lineH, gapH)
        val top = (contentH() - total) / 2f - dp(12f)
        val cx = width * 0.35f
        gua(canvas, cx, top, w, lineH, gapH, s.six,
            lineAlpha = { idx -> seq(idx, 6) }, growBy = { idx -> seq(idx, 6) })
        text(canvas, "六爻　变在下 · 本在上", cx, top + total + dp(30f), 9.5f, ink3, Paint.Align.CENTER)

        val sx = width * 0.71f
        val sw = dp(50f)
        val sh = dp(5f)
        val sg = dp(6.5f)
        val th = guaHeight(3, sh, sg)
        // 互本对齐六爻上半（本卦），互变对齐下半（变卦）
        val y1 = top + total * 0.25f - th / 2f
        gua(canvas, sx, y1, sw, sh, sg, s.huBen.lines, alpha = seq(3, 5), growBy = { seq(3, 5) })
        text(canvas, "互本 ${s.huBen.name}", sx + dp(38f), y1 + th / 2f + dp(4f), 11f, ink2)
        val y2 = top + total * 0.75f - th / 2f
        gua(canvas, sx, y2, sw, sh, sg, s.huBian.lines, alpha = seq(4, 5), growBy = { seq(4, 5) })
        text(canvas, "互变 ${s.huBian.name}", sx + dp(38f), y2 + th / 2f + dp(4f), 11f, ink2)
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
        // 十二宫按正方形边长居中，不随舞台高度拉成竖长条
        val cell = min((width - pad * 2 - gap * 3) / 4f, (contentH() - pad * 2 - gap * 3) / 4f)
        val originX = (width - (cell * 4 + gap * 3)) / 2f
        val originY = (contentH() - (cell * 4 + gap * 3)) / 2f
        val alpha = appear()

        for (r in 0..3) {
            for (c in 0..3) {
                val zhi = grid[r][c]
                if (zhi.isEmpty()) continue
                val left = originX + c * (cell + gap)
                val top = originY + r * (cell + gap)
                val ap = seq(zhiOrder.indexOf(zhi), 13)
                if (ap <= 0f) continue
                val a = alpha * (0.25f + 0.75f * ap)
                box(canvas, RectF(left, top, left + cell, top + cell), card, gridLine(), a)
                val full = s.gongFull[zhiOrder.indexOf(zhi)]
                val name = PaipanDemoBuilder.shortName(full)
                text(
                    canvas, name, left + cell / 2f, top + cell / 2f + dp(4f),
                    if (name.length > 1) 15f else 17f, ink, Paint.Align.CENTER, a, bold = true
                )
                text(
                    canvas, zhi, left + cell / 2f, top + cell - dp(7f),
                    8f, ink3, Paint.Align.CENTER, a * 0.9f
                )
            }
        }
        // 中央 2×2：淡主题底，与环格区分层次
        val cl = originX + cell + gap
        val ct = originY + cell + gap
        val cr = cl + cell * 2 + gap
        val cb = ct + cell * 2 + gap
        val ca = alpha * (0.25f + 0.75f * seq(12, 13))
        fillPaint.color = accent
        fillPaint.alpha = (14 * ca).toInt()
        canvas.drawRoundRect(RectF(cl, ct, cr, cb), dp(6f), dp(6f), fillPaint)
        val items = listOf(
            "本卦" to s.ben, "变卦" to s.bian,
            "互本" to s.huBen, "互变" to s.huBian
        )
        // 中央四卦按「卦符显示」偏好呈现：文字 / 文字 + 卦符 / 仅卦符
        val glyphMode = GuaGlyphPrefs.mode(context)
        val colored = GuaGlyphPrefs.elementColorEnabled(context)
        val colW = (cell * 2 + gap) / 2f
        val rowH2 = (cell * 2 + gap) / 2f
        items.forEachIndexed { i, (label, gua) ->
            val cx = cl + (i % 2) * colW + colW / 2f
            val cy = ct + (i / 2) * rowH2 + rowH2 / 2f
            val glyph = BaguaSymbol.tri(gua.lines)
            val glyphColor = if (colored) {
                BaguaSymbol.element(gua.lines)?.let { GuaElementColor.color(it) } ?: ink
            } else ink
            when (glyphMode) {
                GuaGlyphPrefs.MODE_TEXT -> {
                    text(canvas, label, cx, cy - dp(4f), 9f, ink3, Paint.Align.CENTER, ca)
                    text(canvas, gua.name, cx, cy + dp(13f), 13f, ink, Paint.Align.CENTER, ca)
                }
                GuaGlyphPrefs.MODE_TEXT_SYMBOL -> {
                    // 盘面格子小，名字与卦符并排一行：名字居中偏左，卦符偏右并单独上色
                    // 名字与卦符并排：名字 13f、卦符 15f，整体比上一版大一档
                    text(canvas, label, cx, cy - dp(4f), 9f, ink3, Paint.Align.CENTER, ca)
                    text(canvas, gua.name, cx - dp(8f), cy + dp(13f), 13f, ink, Paint.Align.CENTER, ca)
                    text(canvas, glyph, cx + dp(9f), cy + dp(13f), 15f, glyphColor, Paint.Align.CENTER, ca)
                }
                else -> {
                    text(canvas, label, cx, cy - dp(11f), 9f, ink3, Paint.Align.CENTER, ca)
                    text(canvas, glyph, cx, cy + dp(11f), 21f, glyphColor, Paint.Align.CENTER, ca)
                }
            }
        }
    }

    // endregion

    // region 九爻

    private fun drawJiu(canvas: Canvas, d0: PaipanDemo) {
        val chart = d0.jiu ?: return
        if (step >= 4) drawJiuNine(canvas, chart) else drawJiuColumn(canvas, chart)
    }

    /** 第 1–4 步：从上到下排出位次、象、爻线、顺逆符号，三才分组 */
    private fun drawJiuColumn(canvas: Canvas, chart: NineYaoCalculator.Chart) {
        val left = dp(14f)
        val alpha = appear()
        val groupH = dp(21f)
        val legendH = if (step >= 3) dp(34f) else 0f
        val rowsAvail = contentH() - groupH * 3 - legendH - dp(8f)
        val rowH = rowsAvail / 9f
        var y = dp(6f)
        val yaoCx = width * 0.62f
        val yaoW = dp(60f)
        val markCx = width - left - dp(16f)
        val markR = dp(5.2f)

        // 第 4 步：顺逆语义图例，符号与文字对照
        if (step >= 3) {
            jiuLegend(canvas, y, alpha)
            y += legendH
        }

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
                fillPaint.alpha = (255 * ga * 0.85f).toInt()
                canvas.drawRect(left, y + groupH - dp(3f), width - left, y + groupH - dp(2.4f), fillPaint)
                y += groupH
            }
            val step1 = seq(order, 9)
            val ap = 0.18f + 0.82f * step1
            val shift = (1f - step1) * dp(5f)
            val cy = y + rowH / 2 + shift

            if (step >= 3 && p.master) {
                fillPaint.color = accent
                fillPaint.alpha = (16 * alpha * step1).toInt()
                canvas.drawRoundRect(
                    RectF(left - dp(5f), y + dp(1f), width - left + dp(5f), y + rowH - dp(1f)),
                    dp(4f), dp(4f), fillPaint
                )
            }
            // 位次（9 · 上中）常驻，作为整盘的骨架
            text(
                canvas, PaipanDemoBuilder.ninePositionName(p.number), left,
                cy + dp(3.5f), 9.5f, ink3, alpha = alpha * 0.9f
            )
            // 第 1 步：右端标出所属三才的经卦
            if (step == 0) {
                val seg = when (p.number) {
                    in 7..9 -> chart.upper
                    in 4..6 -> chart.middle
                    else -> chart.lower
                }
                text(
                    canvas, seg.name, width - left, cy + dp(4f),
                    11f, ink3, Paint.Align.RIGHT, alpha * 0.85f
                )
            }
            // 第 2 步：叠爻——从上往下一行一行落定
            if (step >= 1) {
                yao(
                    canvas, yaoCx, cy, yaoW,
                    dp(7f) * (0.4f + 0.6f * step1), p.line == 1, ink, ap,
                    grow = step1
                )
            }
            // 第 3 步：配象
            if (step >= 2) {
                text(
                    canvas, PaipanDemoBuilder.nineImageName(p.number), left + dp(56f),
                    cy + dp(4f), 12f, ink2, alpha = alpha * step1
                )
            }
            // 第 4 步：几何绘制顺逆符号，主爻行淡底同时亮
            if (step >= 3) {
                jiuGlyph(canvas, jiuGlyphOf(p), jiuColorOf(p), markCx, cy, markR, alpha * step1)
            }
            fillPaint.color = line
            fillPaint.alpha = (255 * alpha * 0.4f).toInt()
            canvas.drawRect(left, y + rowH - dp(0.5f), width - left, y + rowH, fillPaint)
            y += rowH
        }
    }

    /** 第 5 步：洛书九宫成盘（利4 权9 运2 / 势3 主5 时7 / 威8 产1 功6） */
    private fun drawJiuNine(canvas: Canvas, chart: NineYaoCalculator.Chart) {
        val left = dp(14f)
        val alpha = appear()
        val titleH = dp(30f)
        val legendH = dp(34f)
        text(
            canvas, "${chart.arrayName}　三才 ${chart.code}", width / 2f, dp(19f),
            11.5f, ink2, Paint.Align.CENTER, alpha, bold = true
        )
        fillPaint.color = line
        fillPaint.alpha = (255 * alpha * 0.6f).toInt()
        canvas.drawRect(left, titleH - dp(2f), width - left, titleH - dp(1.5f), fillPaint)

        val availH = contentH() - titleH - legendH - dp(10f)
        val gap = dp(5f)
        val pad = dp(8f)
        val cell = min((width - pad * 2 - gap * 2) / 3f, (availH - gap * 2) / 3f)
        val originX = (width - (cell * 3 + gap * 2)) / 2f
        val originY = titleH + (availH - (cell * 3 + gap * 2)) / 2f
        // 装盘次序：中宫 → 四正 → 四隅
        val orderOf = mapOf(5 to 0, 9 to 1, 1 to 2, 3 to 3, 7 to 4, 4 to 5, 2 to 6, 8 to 7, 6 to 8)

        for (r in 0..2) {
            for (c in 0..2) {
                val num = luoShuGrid[r][c]
                val p = chart.positions[num - 1]
                val ap = seq(orderOf[num] ?: 0, 9)
                val a = alpha * (0.25f + 0.75f * ap)
                val l = originX + c * (cell + gap)
                val t = originY + r * (cell + gap)
                val isCenter = num == 5
                canvas.save()
                val k = 0.92f + 0.08f * ap
                canvas.scale(k, k, l + cell / 2f, t + cell / 2f)
                box(
                    canvas, RectF(l, t, l + cell, t + cell),
                    if (isCenter) ColorUtils.setAlphaComponent(accent, 14) else card,
                    if (isCenter) ColorUtils.setAlphaComponent(accent, 90) else gridLine(), a
                )
                // 上：象义名 + 洛书数
                text(
                    canvas, PaipanDemoBuilder.nineImageName(num), l + dp(7f), t + dp(16f),
                    10.5f, if (isCenter) accent else ink2, alpha = a, bold = isCenter
                )
                text(
                    canvas, num.toString(), l + cell - dp(7f), t + dp(15f),
                    8.5f, ink3, Paint.Align.RIGHT, a * 0.85f
                )
                // 中：几何爻线
                yao(
                    canvas, l + cell / 2f, t + cell * 0.52f, cell * 0.46f, dp(7f),
                    p.line == 1, ink, a, gapRatio = 0.22f, grow = ap
                )
                // 下：几何顺逆符号
                jiuGlyph(
                    canvas, jiuGlyphOf(p), jiuColorOf(p), l + cell / 2f,
                    t + cell - dp(16f), dp(6.2f), a
                )
                canvas.restore()
            }
        }
        jiuLegend(canvas, contentH() - legendH + dp(2f), alpha)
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
        val rowH = ((contentH() - dp(20f)) / 4f).coerceAtMost(dp(76f))
        val top = (contentH() - rowH * 4) / 2f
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
            text(canvas, "$num", dp(14f), cy + rowH / 2 + dp(16f) + shift, 17f, ink, alpha = a, bold = true)
            gua(
                canvas, dp(104f), cy + rowH / 2 - guaHeight(3, dp(5.5f), dp(6.5f)) / 2 + shift,
                dp(56f), dp(5.5f), dp(6.5f), gua.lines, alpha = a, growBy = { ap }
            )
            text(
                canvas, "${gua.name}（${PaipanDemoBuilder.nature(gua)}）",
                dp(158f), cy + rowH / 2 + dp(4f) + shift, 13f, ink2, alpha = a
            )
        }
    }

    /** 第 2/3/4/6 步：九宫地盘与天盘，格子按洛书次序逐个落定 */
    private fun drawXiaoNine(canvas: Canvas, d0: PaipanDemo) {
        val x = d0.xiao ?: return
        val chart = x.chart
        val pad = dp(10f)
        val gap = dp(5f)
        // 九宫保持正方，整体在舞台内居中，避免高屏上被拉成竖格
        val cell = min((width - pad * 2 - gap * 2) / 3f, (contentH() - pad * 2 - gap * 2) / 3f)
        val originX = (width - (cell * 3 + gap * 2)) / 2f
        val originY = (contentH() - (cell * 3 + gap * 2)) / 2f
        val alpha = appear()
        // 出场次序：中宫 → 四正 → 四隅，跟装盘顺序一致
        val orderOf = mapOf(5 to 0, 9 to 1, 1 to 2, 3 to 3, 7 to 4, 4 to 5, 2 to 6, 8 to 7, 6 to 8)

        for (r in 0..2) {
            for (c in 0..2) {
                val num = luoShuGrid[r][c]
                val palace = chart.palace(num) ?: continue
                val left = originX + c * (cell + gap)
                val top = originY + r * (cell + gap)
                val ap = seq(orderOf[num] ?: 0, 9)
                val a = alpha * (0.25f + 0.75f * ap)
                // 逐格微缩放落定，避免整盘一起跳出
                val k = 0.90f + 0.10f * ap
                canvas.save()
                canvas.scale(k, k, left + cell / 2f, top + cell / 2f)

                val isCenter = num == 5
                box(
                    canvas, RectF(left, top, left + cell, top + cell),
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
                            canvas, di, left + cell / 2f, top + cell / 2f + dp(9f),
                            18f, ink3, Paint.Align.CENTER, a
                        )
                    }
                } else if (!filled) {
                    text(
                        canvas, "中宫", left + cell / 2f, top + cell / 2f + dp(6f),
                        14f, ink2, Paint.Align.CENTER, a * 0.9f
                    )
                }

                if (filled && palace.diPan != null) {
                    val ga = a * (0.3f + 0.7f * ap)
                    val gw = dp(46f)
                    val gh = dp(5f)
                    val gg = dp(6f)
                    val gTop = top + cell * 0.30f - guaHeight(3, gh, gg) / 2
                    gua(canvas, left + cell / 2f, gTop, gw, gh, gg, palace.tianPan.lines,
                        alpha = ga, growBy = { ap })
                    text(
                        canvas, palace.tianPan.name, left + cell / 2f,
                        gTop + guaHeight(3, gh, gg) + dp(15f),
                        12.5f, ink, Paint.Align.CENTER, ga, bold = true
                    )
                    text(
                        canvas, palace.source, left + dp(7f), top + cell - dp(7f),
                        8f, ink3, Paint.Align.LEFT, ga * 0.9f
                    )
                    if (step >= 5) {
                        palace.relation?.let { rel ->
                            val bad = rel.result in setOf("凶", "害", "悔", "吝")
                            text(
                                canvas, "${rel.match}·${rel.result}",
                                left + cell - dp(7f), top + cell - dp(7f),
                                8.5f, if (bad) ni else shun, Paint.Align.RIGHT, ga
                            )
                        }
                    }
                }
                // 中宫重卦
                if (isCenter && filled) {
                    val ga = a * (0.3f + 0.7f * ap)
                    val gh = dp(4.5f)
                    val gg = dp(5f)
                    val gTop = top + cell * 0.30f - guaHeight(6, gh, gg) / 2
                    gua(canvas, left + cell / 2f, gTop, dp(40f), gh, gg, chart.centerLines,
                        alpha = ga, growBy = { ap })
                    text(
                        canvas, chart.centerHexName, left + cell / 2f,
                        gTop + guaHeight(6, gh, gg) + dp(15f),
                        10.5f, ink, Paint.Align.CENTER, ga, bold = true
                    )
                }
                // 洛书数角标
                text(
                    canvas, num.toString(), left + cell - dp(7f), top + dp(13f),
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
        val rowH = dp(40f)
        val top = (contentH() - rowH * rows.size) / 2f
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
