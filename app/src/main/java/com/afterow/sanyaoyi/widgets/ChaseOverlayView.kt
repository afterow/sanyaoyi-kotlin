package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 小成图「追卦」连线层：盖在九宫盘上方，只画线，不接事件。
 *
 * 小成图读法的关键一步是「卦归本宫」——某一宫的天盘卦，在後天八卦里另有自己的位置，
 * 那条从这一宫指向那一宫的路径，传统上靠读者自己在心里走。这一层把它画出来：
 * 点一宫，从格心引一条弧到它天盘卦的本宫，接着点还能继续往下追，形成一条链。
 *
 * 只做视觉，不参与排盘：线的起止完全由 [show] 传入的矩形决定，
 * 盘面数据仍以 [com.afterow.sanyaoyi.utils.XiaoChengTuCalculator] 为准。
 */
class ChaseOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    /** 追卦链：宫数按点击顺序排列，相邻两项画一条弧 */
    private var chain: List<Int> = emptyList()

    /** 宫数 → 本层坐标系里的格子矩形（由页面用 offsetDescendantRectToMyCoords 换来） */
    private var rects: Map<Int, RectF> = emptyMap()

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = AppColors.c(R.color.c_8d6e2f)
    }
    private val path = Path()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** 换一条链：链为空即整层清空 */
    fun show(chain: List<Int>, rects: Map<Int, RectF>) {
        this.chain = chain
        this.rects = rects
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (chain.size < 2) return

        chain.zipWithNext().forEachIndexed { index, (from, to) ->
            val a = rects[from] ?: return@forEachIndexed
            val b = rects[to] ?: return@forEachIndexed
            val last = index == chain.size - 2
            val alpha = when {
                last -> 230
                index == chain.size - 3 -> 120
                else -> 70
            }
            drawArc(canvas, a, b, alpha, last)
        }
    }

    /** 两格之间一条微弯的弧；起止点各自从格心退出半个格，免得压住卦名 */
    private fun drawArc(canvas: Canvas, a: RectF, b: RectF, alpha: Int, arrow: Boolean) {
        val ax = a.centerX()
        val ay = a.centerY()
        val bx = b.centerX()
        val by = b.centerY()
        val dx = bx - ax
        val dy = by - ay
        val len = hypot(dx, dy).takeIf { it > 1f } ?: return
        val ux = dx / len
        val uy = dy / len

        val padA = minOf(a.width(), a.height()) * 0.42f
        val padB = minOf(b.width(), b.height()) * 0.42f
        val sx = ax + ux * padA
        val sy = ay + uy * padA
        val ex = bx - ux * padB
        val ey = by - uy * padB

        val midX = (sx + ex) / 2f
        val midY = (sy + ey) / 2f
        val bend = 0.14f
        val cx = midX - uy * len * bend
        val cy = midY + ux * len * bend

        line.alpha = alpha
        line.strokeWidth = dp(if (arrow) 1.7f else 1.2f)
        if (arrow) line.pathEffect = null
        else line.pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(5f), dp(4f)), 0f)
        path.reset()
        path.moveTo(sx, sy)
        path.quadTo(cx, cy, ex, ey)
        canvas.drawPath(path, line)

        if (arrow) {
            // 指尖两撇：沿末段切线方向回折，不依赖 PathMeasure
            val tx = ex - cx
            val ty = ey - cy
            val tl = hypot(tx, ty).takeIf { it > 1f } ?: return
            val nx = tx / tl
            val ny = ty / tl
            val size = dp(9f)
            val spread = 0.5f
            listOf(-spread, spread).forEach { sgn ->
                val rx = nx * cos(sgn) - ny * sin(sgn)
                val ry = nx * sin(sgn) + ny * cos(sgn)
                canvas.drawLine(ex, ey, ex - rx * size, ey - ry * size, line)
            }
        }
    }

}
