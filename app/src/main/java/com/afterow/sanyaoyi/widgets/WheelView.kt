package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import com.afterow.sanyaoyi.Appearance
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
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
 *
 * 手感：拖动越界有橡皮筋阻尼、松手按甩动速度惯性滚动并平滑吸附；
 * 滚动跨过一格时触发一次轻振动（拖动和惯性滚动都会触发）。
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

    /** 是否开启跨格振动反馈 */
    var hapticEnabled = true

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

    // —— 振动器（兼容新旧 API）——
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    /** 越格短振：轻微、克制，避免连续滑动时嗡鸣 */
    private fun tickHaptic() {
        if (!hapticEnabled) return
        val v = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(12, 45))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(12)
        }
    }

    fun setItems(newItems: List<String>, selectedIndex: Int = 0) {
        items = newItems
        scrollY = selectedIndex.coerceIn(0, maxOf(0, items.size - 1)).toFloat()
        lastNotified = -1
        lastHapticIndex = getSelected()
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
            maybeHaptic()   // 惯性滚动跨格也震动
            invalidate()
            postInvalidate()
        } else if (!dragging && items.isNotEmpty()) {
            notifySelection()
        }
        super.computeScroll()
    }

    private fun maxScroll() = maxOf(0, items.size - 1).toFloat()

    private fun constrainScroll() {
        val max = maxScroll()
        if (scrollY < 0f) scrollY = 0f
        if (scrollY > max) scrollY = max
    }

    /** 橡皮筋阻力：越界后位移按 0.35 衰减 */
    private fun rubberBand(raw: Float): Float {
        val max = maxScroll()
        return when {
            raw < 0f -> raw * 0.35f
            raw > max -> max + (raw - max) * 0.35f
            else -> raw
        }
    }

    private var lastNotified = -1
    private var lastHapticIndex = -1

    /** 滚动停稳后通知当前选中项 */
    private fun notifySelection() {
        val idx = getSelected()
        if (idx != lastNotified) {
            lastNotified = idx
            items.getOrNull(idx)?.let { onSelectedListener?.invoke(idx, it) }
        }
    }

    /** 每跨过一个整格触发一次振动（拖动与惯性滚动共用） */
    private fun maybeHaptic() {
        val idx = getSelected()
        if (idx != lastHapticIndex) {
            lastHapticIndex = idx
            tickHaptic()
        }
    }

    private var lastTouchY = 0f
    private var downY = 0f
    private var dragging = false
    private var velocityTracker: VelocityTracker? = null

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                scroller.forceFinished(true)
                if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                lastTouchY = event.y
                downY = event.y
                dragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = event.y - lastTouchY
                scrollY = rubberBand(scrollY - dy / itemHeight)
                lastTouchY = event.y
                maybeHaptic()   // 拖动滚动跨格时震动
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                val vt = velocityTracker
                if (event.actionMasked == MotionEvent.ACTION_UP && vt != null) {
                    vt.addMovement(event)
                    vt.computeCurrentVelocity(1000)
                    val vPx = vt.yVelocity
                    // 速度(px/s) ÷ 行高 = 行/s，再乘 0.25s 惯性时间常数；最多甩 6 格
                    val flingRows = (-vPx / itemHeight * 250f / 1000f).coerceIn(-6f, 6f)
                    val base = scrollY.roundToInt().toFloat()
                    var target = (base + flingRows).coerceIn(0f, maxScroll())
                    val totalDy = event.y - downY
                    if (abs(totalDy) < itemHeight * 0.35f && abs(vPx) < 400f) {
                        target = scrollY.roundToInt().toFloat()
                    }
                    val curPx = (scrollY * itemHeight).toInt()
                    val targetPx = (target * itemHeight).toInt()
                    if (targetPx == curPx) {
                        notifySelection()
                    } else {
                        scroller.startScroll(0, curPx, 0, targetPx - curPx, 320)
                        invalidate()
                    }
                } else {
                    scroller.startScroll(0, (scrollY * itemHeight).toInt(), 0,
                        ((scrollY.roundToInt() - scrollY) * itemHeight).toInt(), 200)
                    notifySelection()
                    invalidate()
                }
                vt?.recycle()
                velocityTracker = null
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
