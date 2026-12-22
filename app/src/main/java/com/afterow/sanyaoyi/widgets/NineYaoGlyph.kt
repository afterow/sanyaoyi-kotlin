package com.afterow.sanyaoyi.widgets

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.afterow.sanyaoyi.widgets.NineYaoWheelView.Symbol

/**
 * 九爻一格的画法：位名、顺逆符号、爻线。
 *
 * 圆图、下方九爻列、换盘形变三者共用这一份几何绘制，避免三处各画一遍走形。
 * 全部用线段与圆绘制，不依赖字体里的 ━ ○ ╳ ⊕ 字形（这些字符在回退字体里会错位）。
 * 所有尺寸都相对「半径」或直接给像素，[alpha] 用于换盘形变时按进度淡入淡出。
 */
internal object NineYaoGlyph {

    /** 名、符号、爻线的基准尺寸（相对半径） */
    const val NAME_SIZE = 0.125f
    const val MARK_SIZE = 0.048f
    const val BAR_WIDTH = 0.17f

    /** 井字弦到圆心的距离（相对半径），与书中中宫约三分之一直径的比例相合 */
    const val CHORD = 0.36f

    /** 名、符号、爻线在格内的固定偏移（相对半径）：三列两行，全盘统一 */
    const val NAME_DX = -0.075f
    const val MARK_DX = 0.10f
    const val NAME_DY = -0.105f
    const val BAR_DY = 0.075f

    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    /**
     * 一格两行，整体居中在格心：
     * 第一行「位名 + 顺逆符号」（书里就是「利×」「权○」这样并排），
     * 第二行爻线（阳爻整条、阴爻中分两段），行间留足空隙，互不相碰。
     *
     * [flip] 为真时整体翻转：名朝外落到下侧、爻线靠内，上下排距格线的余量才一致。
     */
    fun drawCell(
        canvas: Canvas,
        cell: NineYaoWheelView.Cell,
        cx: Float,
        cy: Float,
        radius: Float,
        scale: Float = 1f,
        flip: Boolean = false,
        alpha: Int = 255
    ) {
        val dir = if (flip) -1f else 1f
        val nameSize = radius * NAME_SIZE * scale
        val nameCx = cx + radius * NAME_DX
        val markCx = cx + radius * MARK_DX
        val nameCy = cy + dir * radius * NAME_DY

        text.color = cell.color
        text.textSize = nameSize
        text.alpha = alpha
        canvas.drawText(cell.name, nameCx, nameCy + nameSize * 0.36f, text)

        drawMark(
            canvas, cell.symbol, cell.color, markCx, nameCy,
            radius * MARK_SIZE * scale, radius * MARK_SIZE * scale * 1.55f, alpha
        )

        val barY = cy + dir * radius * BAR_DY
        val barWidth = radius * BAR_WIDTH * scale
        val barHeight = radius * 0.0125f * scale
        fill.color = cell.color
        fill.alpha = alpha
        val halfBar = barWidth / 2f
        val notch = barWidth * 0.18f
        if (cell.yang) {
            canvas.drawRect(cx - halfBar, barY - barHeight, cx + halfBar, barY + barHeight, fill)
        } else {
            canvas.drawRect(cx - halfBar, barY - barHeight, cx - notch / 2f, barY + barHeight, fill)
            canvas.drawRect(cx + notch / 2f, barY - barHeight, cx + halfBar, barY + barHeight, fill)
        }
        fill.alpha = 255
    }

    /** ○ 顺、╳ 逆、⊕ 逆而可化；主爻写「动/静」。全部细线条手绘。 */
    fun drawMark(
        canvas: Canvas,
        symbol: Symbol,
        color: Int,
        x: Float,
        y: Float,
        radius: Float,
        textSize: Float,
        alpha: Int = 255
    ) {
        mark.color = color
        mark.alpha = alpha
        mark.strokeWidth = radius * 0.22f
        mark.strokeCap = Paint.Cap.ROUND
        mark.style = Paint.Style.STROKE
        when (symbol) {
            Symbol.SHUN -> canvas.drawCircle(x, y, radius * 0.86f, mark)
            Symbol.HUA -> {
                canvas.drawCircle(x, y, radius * 0.86f, mark)
                val arm = radius * 0.52f
                canvas.drawLine(x - arm, y, x + arm, y, mark)
                canvas.drawLine(x, y - arm, x, y + arm, mark)
            }
            Symbol.NI -> {
                val r = radius * 0.62f
                canvas.drawLine(x - r, y - r, x + r, y + r, mark)
                canvas.drawLine(x - r, y + r, x + r, y - r, mark)
            }
            Symbol.DONG, Symbol.JING -> {
                mark.style = Paint.Style.FILL
                mark.textSize = textSize
                mark.textAlign = Paint.Align.CENTER
                mark.typeface = Typeface.DEFAULT
                canvas.drawText(if (symbol == Symbol.DONG) "动" else "静", x, y + textSize * 0.36f, mark)
                mark.typeface = Typeface.DEFAULT_BOLD
            }
        }
        mark.strokeCap = Paint.Cap.BUTT
        mark.style = Paint.Style.FILL
        mark.alpha = 255
    }
}
