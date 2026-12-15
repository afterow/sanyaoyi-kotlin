package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import com.afterow.sanyaoyi.Appearance
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Scroller
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 竖直滚轮选择器（仿问真时间选择）：中心高亮胶囊 + 上下渐隐，支持拖动与惯性滚动。
 * 非循环：滚到首尾停止。中心始终对齐一个 item。
 */
class WheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val itemHeight = 42f * density          // 每行高度
    private val visibleCount = 5                     // 可见行数（奇数）
    private var items: List<String> = emptyList()

    /** 当前滚动偏移，单位=行。0 表示第 0 项在中心 */
    private var scrollY = 0f
    private var scroller = Scroller(context, DecelerateInterpolator())

    var onSelectedListener: ((index: Int, value: String) -> Unit)? = null

    // taste：特大 / 常规两级拉开（28 : 15），无中间档；一墨即强调。夜间整体反色
    private val dark = Appearance.isDark(context)
    private val selectedColor = if (dark) 0xFFEDEAE3.toInt() else 0xFF1C1C1E.toInt()
    private val normalColor = if (dark) 0xFF8A8B8F.toInt() else 0xFFAEAAAE.toInt()
    private val centerBarColor = if (dark) 0xFF3A3A3C.toInt() else 0xFFE2E2E8.toInt()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 15f * density
        isFakeBoldText = false
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 28f * density
        isFakeBoldText = true
        color = selectedColor
    }
    private val centerBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = centerBarColor   // 底色台阶（明确深于容器），不是描边
        style = Paint.Style.FILL
    }

    fun setItems(newItems: List<String>, selectedIndex: Int = 0) {
        items = newItems
        scrollY = selectedIndex.coerceIn(0, maxOf(0, items.size - 1)).toFloat()
        lastNotified = -1
        invalidate()
    }

    fun setSelected(index: Int, smooth: Boolean = false) {
        val target = index.coerceIn(0, maxOf(0, items.size - 1)).toFloat()
        if (smooth) {
            scroller.startScroll(0, (scrollY * itemHeight).toInt(), 0,
                ((target - scrollY) * itemHeight).toInt(), 300)
        } else {
            scrollY = target
        }
        invalidate()
    }

    fun getSelected(): Int = scrollY.roundToInt().coerceIn(0, maxOf(0, items.size - 1))

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollY = scroller.currY / itemHeight
            constrainScroll()
            invalidate()
            postInvalidate()
        } else if (!dragging && items.isNotEmpty()) {
            notifySelection()
        }
        super.computeScroll()
    }

    private fun constrainScroll() {
        val max = maxOf(0, items.size - 1).toFloat()
        if (scrollY < 0f) scrollY = 0f
        if (scrollY > max) scrollY = max
    }

    private var lastNotified = -1

    /** 滚动停稳后通知当前选中项 */
    private fun notifySelection() {
        val idx = getSelected()
        if (idx != lastNotified) {
            lastNotified = idx
            items.getOrNull(idx)?.let { onSelectedListener?.invoke(idx, it) }
        }
    }

    private var lastTouchY = 0f
    private var downY = 0f
    private var dragging = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                scroller.forceFinished(true)
                lastTouchY = event.y
                downY = event.y
                dragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - lastTouchY
                scrollY -= dy / itemHeight
                lastTouchY = event.y
                constrainScroll()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                // 简单惯性：根据总位移估算速度，snap 到最近项
                val totalDy = event.y - downY
                val flingRows = (-totalDy / itemHeight * 0.35f).roundToInt()
                val target = (scrollY.roundToInt() + flingRows).coerceIn(0, maxOf(0, items.size - 1))
                val targetPx = (target * itemHeight).toInt()
                val curPx = (scrollY * itemHeight).toInt()
                if (targetPx == curPx) {
                    notifySelection()
                } else {
                    scroller.startScroll(0, curPx, 0, targetPx - curPx, 260)
                    invalidate()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val centerY = height / 2f
        val half = visibleCount / 2

        // 中心高亮胶囊：整行淡冷灰台阶，柔和圆角
        val barTop = centerY - itemHeight / 2f
        val rect = RectF(4f * density, barTop, width - 4f * density, barTop + itemHeight)
        val r = 12f * density
        canvas.drawRoundRect(rect, r, r, centerBarPaint)

        if (items.isEmpty()) return
        val base = scrollY
        for (i in 0 until items.size) {
            val offset = i - base
            if (offset < -half - 1 || offset > half + 1) continue
            val y = centerY + offset * itemHeight
            val dist = abs(offset)
            val alpha = when {
                dist < 0.5f -> 255
                dist >= half + 1f -> 0
                else -> (255 * (1f - (dist - 0.5f) / (half + 0.5f))).toInt().coerceIn(0, 255)
            }
            val paint = if (dist < 0.5f) selectedPaint else textPaint
            paint.alpha = alpha
            paint.color = if (dist < 0.5f) selectedColor
                else (normalColor and 0x00FFFFFF) or (alpha shl 24)
            val fm = paint.fontMetrics
            val baseline = y - (fm.ascent + fm.descent) / 2f
            canvas.drawText(items[i], width / 2f, baseline, paint)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (itemHeight * visibleCount).toInt()
        setMeasuredDimension(
            resolveSize(View.getDefaultSize(0, widthMeasureSpec), widthMeasureSpec),
            resolveSize(h, heightMeasureSpec)
        )
    }
}
