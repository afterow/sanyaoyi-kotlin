package com.afterow.sanyaoyi.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 换盘形变：方框九宫 → 圆形洛书盘（或反向）时，九个爻位真正「飞」到新位置。
 *
 * 做法是把方框里的九个格子内容与圆盘的格位画在同一块画布上，按进度插值：
 * 位置从方框格心线性移到圆盘格心，字号从 13sp 收到圆盘字号，
 * 方框格子的文字先淡出、圆盘的「名 + 符号 + 爻线」在后半程淡入，
 * 圆环与井字弦随进度显现。结束由 [onFinished] 回调，交给页面切到真正的圆盘视图。
 */
class BoardMorphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /**
     * 一位的形变参数。
     * [view] 是方框盘里的格子（直接绘制它本身，字色、字重与真身一致，不会在起止帧跳变）。
     */
    class Cell(
        val view: View,
        val fromX: Float,
        val fromY: Float,
        val toX: Float,
        val toY: Float,
        val radius: Float,
        val slotScale: Float,
        val flip: Boolean,
        val target: NineYaoWheelView.Cell
    )

    var cells: List<Cell> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /** 下半九爻列的来源：形变期间由它把列表按进度画进来，避免中途空出一大块 */
    var listSource: NineYaoWheelView? = null

    /** 圆环圆心与半径（本视图坐标） */
    var circleX = 0f
    var circleY = 0f
    var circleR = 0f

    /** 方框文字是「进场」的一方（圆盘 → 方框时为真），决定两套内容谁先退 */
    var boxIncoming = false

    /** 形变结束（进度到 1 且动画自然走完）时回调 */
    var onFinished: (() -> Unit)? = null

    /** 单帧快照用的固定进度：非空时 onDraw 只按这个进度画，不跑动画 */
    internal var frozenProgress: Float? = null

    private var progress = 0f
    private var animator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private companion object {
        /** 中段绕中宫偏转的角度（弧度），约 26 度：看得出在「转」，又不至于把爻位甩乱 */
        const val SWIRL = 0.45f
    }

    init {
        // 纯装饰层：不吃触摸，手势照旧落到下面真正的盘面上
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun play(durationMs: Long = 380L) {
        animator?.cancel()
        progress = 0f
        invalidate()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            var stopped = false
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    stopped = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // cancel 之后不再回调，否则「切页」也会被当成形变完成去切盘面
                    if (!stopped) onFinished?.invoke()
                }
            })
            start()
        }
    }

    /** 直接跳到终态（页面切走、或用户又点了一次换盘时用），不触发 [onFinished] */
    fun cancel() {
        animator?.cancel()
        animator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawAt(canvas, frozenProgress ?: progress)
    }

    private fun drawAt(canvas: Canvas, t: Float) {
        if (cells.isEmpty()) return
        val eased = t * t * (3f - 2f * t)

        // 圆环与井字弦：随进度显现，末帧与圆盘视图的线条位置、粗细一致，接续时不跳
        if (circleR > 0f) {
            stroke.color = AppColors.c(R.color.c_8d6e2f)
            stroke.alpha = (90 * (if (boxIncoming) 1f - t else t)).toInt()
            stroke.strokeWidth = dp(1f)
            canvas.drawCircle(circleX, circleY, circleR, stroke)
            val offset = circleR * NineYaoGlyph.CHORD
            val half = sqrt((circleR * circleR - offset * offset).coerceAtLeast(0f))
            canvas.drawLine(circleX - offset, circleY - half, circleX - offset, circleY + half, stroke)
            canvas.drawLine(circleX + offset, circleY - half, circleX + offset, circleY + half, stroke)
            canvas.drawLine(circleX - half, circleY - offset, circleX + half, circleY - offset, stroke)
            canvas.drawLine(circleX - half, circleY + offset, circleX + half, circleY + offset, stroke)
            stroke.alpha = 255
        }

        // 谁先退谁先进：往圆盘换时方框文字先淡出、爻象后半程淡入，往方框换时次序相反。
        // 两段只在一小段时间里重叠，不会糊成双层。
        val boxAlpha = if (boxIncoming) (t - 0.35f) / 0.65f else 1f - t / 0.45f
        val boxAlphaInt = (boxAlpha.coerceIn(0f, 1f) * 255).toInt()
        val glyphAlpha = 255 - boxAlphaInt

        // 方框九宫与圆盘格位本来就贴得很近（都是洛书方位），只做直线插值几乎看不出在动。
        // 因此九位绕着中宫一起「转过去」：中段偏转最大、同时向内收一点，首末帧角度为 0、
        // 半径不缩放，必然归位；内收是为了不让边格的文字被甩出盘面卡片外。
        val wave = sin(Math.PI.toFloat() * eased)
        val swirl = wave * SWIRL
        val inset = 1f - 0.16f * wave

        cells.forEach { cell ->
            var cx = cell.fromX + (cell.toX - cell.fromX) * eased
            var cy = cell.fromY + (cell.toY - cell.fromY) * eased
            val dx = cx - circleX
            val dy = cy - circleY
            val distance = sqrt(dx * dx + dy * dy)
            if (distance > 1f) {
                val angle = atan2(dy, dx) + swirl
                val radius = distance * inset
                cx = circleX + cos(angle) * radius
                cy = circleY + sin(angle) * radius
            }

            if (boxAlphaInt > 0 && cell.view.width > 0) {
                // 方框格子整体缩小着飞过去，缩小量按圆盘字号与 13sp 的比例取，末段正好被淡出盖掉
                val scale = 1f - 0.32f * eased
                val save = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), boxAlphaInt)
                canvas.translate(cx, cy)
                canvas.scale(scale, scale)
                canvas.translate(-cell.view.width / 2f, -cell.view.height / 2f)
                cell.view.draw(canvas)
                canvas.restoreToCount(save)
            }

            if (glyphAlpha > 0) {
                NineYaoGlyph.drawCell(
                    canvas, cell.target, cx, cy,
                    cell.radius, cell.slotScale, cell.flip, glyphAlpha
                )
            }
        }

        // 九爻列在圆盘视图里，形变时它整体不可见：由这里按进度补画，末帧与原视图重合
        // 往方框换时这一列跟着圆盘一起退，往圆盘换时后半程进
        val listAlpha = (if (boxIncoming) 1f - t / 0.4f else (t - 0.5f) / 0.5f)
        val listAlphaInt = (listAlpha.coerceIn(0f, 1f) * 255).toInt()
        if (listAlphaInt > 0) listSource?.drawListOn(canvas, listAlphaInt)
    }

}