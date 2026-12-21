package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 小成图「洛书圆图」：与九爻圆图同一套画法——外圆为界、内画井字格分九区，
 * 每区自上而下写「位名+宫数、天盘卦名、三爻爻象、来源·吉凶」；中宫写归藏重卦与六爻。
 *
 * 宫位与方框盘完全一致（洛书：上南下北、左东右西）：
 * ```
 * 上左4 │ 上中9 │ 上右2
 * ──────┼───────┼──────
 * 中左3 │ 中宫5 │ 中右7
 * ──────┼───────┼──────
 * 下左8 │ 下中1 │ 下右6
 * ```
 * 每格内容按所在区间的可用高度自适应：先省末行（来源·吉凶），仍超高再整体缩一档，
 * 保证任何字、任何爻线都落在自己的格子里，不会压到中宫格线或圆边。
 * 爻线用矩形几何绘制（阳爻整条、阴爻中分），不走字体字形；取色与方框盘共用。
 */
class XiaoChengWheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /**
     * 单个宫位，与 [com.afterow.sanyaoyi.utils.XiaoChengTuCalculator.Palace] 一一对应。
     * [lines] 自上而下（上爻在前），[foot] 为「来源·吉凶」，中宫为 null。
     */
    data class Cell(
        val number: Int,           // 洛书宫数 1..9
        val head: String,          // 位名 + 宫数，如「上中9」
        val name: String,          // 卦名；中宫为重卦名
        val lines: List<Boolean>,  // 爻象，自上而下；三爻或中宫六爻
        val foot: String?,         // 来源 · 吉凶
        val color: Int
    )

    var cells: List<Cell> = emptyList()
        set(value) {
            field = value
            contentDescription = value.sortedBy { it.number }
                .joinToString("；") { "${it.head}${it.name}${it.foot ?: ""}" }
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        // 正圆：高度跟宽度，上限 380dp
        val maxHeight = dp(380f).toInt()
        val size = if (width > 0) min(width, maxHeight) else maxHeight
        setMeasuredDimension(width, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) / 2f - dp(10f)
        if (radius <= 0f) return

        stroke.color = AppColors.c(R.color.c_8d6e2f)
        stroke.alpha = 90
        stroke.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, radius, stroke)

        // 井字格：两条竖弦、两条横弦，弦长按圆的方程裁到圆内
        val offset = radius * CHORD
        val halfChord = sqrt((radius * radius - offset * offset).coerceAtLeast(0f))
        canvas.drawLine(cx - offset, cy - halfChord, cx - offset, cy + halfChord, stroke)
        canvas.drawLine(cx + offset, cy - halfChord, cx + offset, cy + halfChord, stroke)
        canvas.drawLine(cx - halfChord, cy - offset, cx + halfChord, cy - offset, stroke)
        canvas.drawLine(cx - halfChord, cy + offset, cx + halfChord, cy + offset, stroke)

        cells.forEach { cell ->
            val spot = SPOT[cell.number] ?: return@forEach
            drawCell(
                canvas, cell,
                cx + spot.first * radius,
                cy + spot.second * radius,
                radius
            )
        }
    }

    /** 一区最多四行：位名、卦名、爻象、来源·吉凶；按区间高度自适应收放 */
    private fun drawCell(canvas: Canvas, cell: Cell, x: Float, y: Float, radius: Float) {
        val isCenter = cell.number == 5
        val isCorner = cell.number in CORNERS

        // 各区可用高度（相对半径）：中宫为格高，四正为半格，四隅为楔形最窄处
        val avail = radius * when {
            isCenter -> 0.68f
            isCorner -> 0.46f
            else -> 0.58f
        }
        val lineCount = cell.lines.size

        // 基础字号与间距（相对半径）
        val headBase = radius * if (isCenter) 0.048f else 0.056f
        val nameBase = radius * if (isCenter) 0.095f else 0.105f
        val footBase = radius * 0.052f
        val widthBase = radius * if (isCenter) 0.175f else 0.19f
        val gapBase = radius * if (isCenter) 0.016f else 0.026f
        val padBase = radius * 0.018f
        val barBase = dp(if (isCenter) 2.1f else 2.4f)

        fun contentHeight(scale: Float, withFoot: Boolean): Float {
            val ls = barBase * scale
            val gap = gapBase * scale
            val linesH = lineCount * ls * 2f + (lineCount - 1) * gap
            return headBase * scale * 1.1f + nameBase * scale * 1.15f + linesH +
                padBase * scale * 2f + (if (withFoot) footBase * scale * 1.25f + padBase * scale else 0f)
        }

        // 四隅与中宫不放末行：楔形区最窄处只有 0.49R，四行必然压到中宫格线
        val hasFoot = cell.foot != null && !isCorner && !isCenter
        var withFoot = hasFoot
        var scale = 1f
        if (contentHeight(scale, withFoot) > avail) {
            if (withFoot) {
                withFoot = false
            }
            if (contentHeight(scale, withFoot) > avail) {
                scale = (avail / contentHeight(1f, false) * 0.98f).coerceIn(0.62f, 1f)
            }
        }

        val headSize = headBase * scale
        val nameSize = nameBase * scale
        val footSize = footBase * scale
        val barWidth = widthBase * scale
        val barHeight = barBase * scale
        val barGap = gapBase * scale
        val pad = padBase * scale
        val linesHeight = lineCount * barHeight * 2f + (lineCount - 1) * barGap
        val total = contentHeight(scale, withFoot)

        var cursor = y - total / 2f

        text.color = cell.color
        text.alpha = 150
        text.typeface = Typeface.DEFAULT
        text.textSize = headSize
        canvas.drawText(cell.head, x, cursor + headSize * 0.92f, text)
        cursor += headSize * 1.1f + pad

        text.alpha = 255
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = nameSize
        canvas.drawText(cell.name, x, cursor + nameSize * 0.88f, text)
        cursor += nameSize * 1.15f + pad

        fill.color = cell.color
        var barCenter = cursor + barHeight
        val halfBar = barWidth / 2f
        val notch = barWidth * 0.26f
        cell.lines.forEach { yang ->
            if (yang) {
                canvas.drawRect(x - halfBar, barCenter - barHeight, x + halfBar, barCenter + barHeight, fill)
            } else {
                canvas.drawRect(x - halfBar, barCenter - barHeight, x - notch / 2f, barCenter + barHeight, fill)
                canvas.drawRect(x + notch / 2f, barCenter - barHeight, x + halfBar, barCenter + barHeight, fill)
            }
            barCenter += barHeight * 2f + barGap
        }
        cursor += linesHeight

        if (withFoot) {
            cursor += pad
            text.alpha = 170
            text.typeface = Typeface.DEFAULT
            text.textSize = footSize
            cell.foot?.let { canvas.drawText(it, x, cursor + footSize * 0.92f, text) }
            text.alpha = 255
        }
    }

    private companion object {
        /** 井字弦到圆心的距离（相对半径） */
        const val CHORD = 0.36f

        /** 四隅宫（楔形区较窄） */
        val CORNERS = setOf(2, 4, 6, 8)

        /** 洛书宫数 → 区位中心（相对半径，x 向右、y 向下） */
        val SPOT = mapOf(
            4 to (-0.56f to -0.56f), 9 to (0f to -0.62f), 2 to (0.56f to -0.56f),
            3 to (-0.62f to 0f), 5 to (0f to 0f), 7 to (0.62f to 0f),
            8 to (-0.56f to 0.56f), 1 to (0f to 0.62f), 6 to (0.56f to 0.56f)
        )
    }
}
