package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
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
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 竖直滚轮选择器（仿问真时间选择）：中心高亮胶囊 + 上下渐隐，支持拖动与惯性滚动。
 * 中心始终对齐一个 item。
 * - loop=false（非循环）：滚到首尾停止，如年份列。
 * - loop=true（循环）：首尾相接无限滚动，如月/日/时/分。用连续虚拟坐标 + 取模绘制，
 *   不复制数据，因此年份这种上万项的列表也能瞬间定位；正反两个方向都不会到头。
 *
 * 手感：像转动机械刻度盘——
 * - 棘爪卡位（detent）：连续位移经 smoothstep 映射到刻度，刻度处"粘住"、格间中点"滑过脊"，
 *   形成一格一格的段落阻力；拖动与惯性滚动都生效。
 * - 每越过一格触发一次短促锐利的"咔哒"振动。
 * - 非循环模式越界有橡皮筋阻尼；循环模式无边界，可一直滚。
 */
class WheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val itemHeight = 42f * density          // 每行高度
    private val visibleCount = 5                     // 可见行数（奇数）
    private var items: List<String> = emptyList()

    /** 循环模式：首尾相接，滚到末尾回到开头；scrollY 为可无限增减的虚拟坐标 */
    var loop = false

    /** 当前滚动偏移，单位=行。0 表示第 0 项在中心 */
    private var scrollY = 0f
    private var scroller = Scroller(context, DecelerateInterpolator())

    var onSelectedListener: ((index: Int, value: String) -> Unit)? = null

    /** 是否开启跨格振动反馈 */
    var hapticEnabled = true

    /** 虚拟行坐标 → 真实下标（循环模式取模，支持负数） */
    private fun wrapIndex(row: Int): Int {
        val n = items.size
        if (n == 0) return 0
        return ((row % n) + n) % n
    }

    /** 把虚拟坐标收敛到与当前中心最接近的等价位置，防止长时间滚动导致浮点数过大 */
    private fun normalizeScroll() {
        val n = items.size
        if (!loop || n == 0) return
        val center = scrollY.roundToInt()
        scrollY += (wrapIndex(center) - center).toFloat()
        dragRaw = scrollY
    }

    // taste：特大 / 常规两级拉开（28 : 15），无中间档；一墨即强调。随主题整体换肤
    private val selectedColor = AppColors.c(R.color.app_text)
    private val normalColor = AppColors.c(R.color.app_text_3)
    private val centerBarColor = AppColors.c(R.color.app_surface_2)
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

    // 参考起卦页 DivinationActivity 翻页震动，降到轻量档：保留双脉冲节奏，避免过强
    private val tickPattern = longArrayOf(0, 45, 30, 35)
    private val tickAmplitudes = intArrayOf(0, 110, 0, 55)

    /** 越格"咔哒"：轻量双脉冲（震45ms → 停30ms → 震35ms） */
    private fun tickHaptic() {
        if (!hapticEnabled) return
        val v = vibrator ?: return
        if (v.hasVibrator()) {
            v.vibrate(VibrationEffect.createWaveform(tickPattern, tickAmplitudes, -1))
        }
    }

    /**
     * 棘爪（detent）映射：把连续位置吸附到整数刻度。
     * smoothstep 在刻度处斜率为 0（粘住），在两格中点斜率最大（滑过脊），
     * 于是连续拖动/惯性会被"分割"成一格一格的段落，形成转动刻度盘的手感。
     */
    private fun detent(raw: Float): Float {
        val i = floor(raw)
        val f = raw - i          // 0..1，当前格内的小数
        return i + f * f * (3f - 2f * f)
    }

    fun setItems(newItems: List<String>, selectedIndex: Int = 0) {
        items = newItems
        val idx = if (loop && items.isNotEmpty()) wrapIndex(selectedIndex)
                  else selectedIndex.coerceIn(0, maxOf(0, items.size - 1))
        scrollY = idx.toFloat()
        dragRaw = scrollY
        lastNotified = -1
        lastHapticIndex = scrollY.roundToInt()
        invalidate()
    }

    /** 设置选中项。loop 模式下选到等价虚拟坐标中离当前最近的一档，走最短路，避免大跳。 */
    fun setSelected(index: Int, smooth: Boolean = false) {
        if (items.isEmpty()) return
        var target = if (loop) {
            val base = wrapIndex(index).toFloat()
            // 在 …,-n,0,n,2n… 中找到离 scrollY 最近的等价位置
            val n = items.size.toFloat()
            base + ((scrollY - base) / n).roundToInt() * n
        } else {
            index.coerceIn(0, items.size - 1).toFloat()
        }
        if (smooth) {
            scroller.startScroll(0, (scrollY * itemHeight).toInt(), 0,
                ((target - scrollY) * itemHeight).toInt(), 300)
        } else {
            scrollY = target
            dragRaw = target
        }
        invalidate()
    }

    fun getSelected(): Int {
        if (items.isEmpty()) return 0
        return if (loop) wrapIndex(scrollY.roundToInt())
               else scrollY.roundToInt().coerceIn(0, items.size - 1)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            // 惯性也走棘爪映射，于是快速滑过时刻度一格格"咔哒"闪过
            val rows = scroller.currY / itemHeight
            scrollY = detent(rows)
            if (!loop) constrainScroll()
            maybeHapticAt(rows)
            invalidate()
            postInvalidate()
        } else if (!dragging && items.isNotEmpty()) {
            normalizeScroll()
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

    /** 橡皮筋阻力：循环模式无边界直接返回；非循环越界后位移按 0.35 衰减 */
    private fun rubberBand(raw: Float): Float {
        if (loop) return raw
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

    /**
     * 每跨过一个刻度触发一次振动。
     * 依据传入的"连续行位置"（手指位移或惯性位置）判断，而不是 detent 粘滞后的
     * 显示位置——这样即使卡位把视觉粘住，手指一跨过整格仍会立刻咔哒一下。
     */
    private fun maybeHapticAt(rows: Float) {
        val idx = if (loop) wrapIndex(rows.roundToInt())
                  else rows.roundToInt().coerceIn(0, maxOf(0, items.size - 1))
        if (idx != lastHapticIndex) {
            lastHapticIndex = idx
            tickHaptic()
        }
    }

    private var lastTouchY = 0f
    private var downY = 0f
    private var dragging = false
    private var velocityTracker: VelocityTracker? = null

    /** 手指连续位移累积（行），再经 detent 映射得到带卡位的显示位置 */
    private var dragRaw = 0f

    /** 滚轮本身不响应点击，但覆盖后无障碍服务才会把它当作可交互控件 */
    override fun performClick(): Boolean = super.performClick()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                scroller.forceFinished(true)
                if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                lastTouchY = event.y
                downY = event.y
                dragRaw = scrollY
                dragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = event.y - lastTouchY
                dragRaw -= dy / itemHeight
                scrollY = rubberBand(detent(dragRaw))
                if (!loop) constrainScroll()
                lastTouchY = event.y
                maybeHapticAt(dragRaw)   // 手指每越过一格"咔哒"一下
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
                    var target = scrollY + flingRows
                    if (!loop) target = target.coerceIn(0f, maxScroll())
                    val totalDy = event.y - downY
                    if (abs(totalDy) < itemHeight * 0.35f && abs(vPx) < 400f) {
                        target = scrollY
                    }
                    val startPx = (scrollY * itemHeight).toInt()
                    val targetPx = (target * itemHeight).toInt()
                    if (targetPx == startPx) {
                        // 直接吸附到最近刻度（松手时的最后一声"咔哒"）
                        smoothSnapTo(target)
                    } else {
                        scroller.startScroll(0, startPx, 0, targetPx - startPx, 320)
                        invalidate()
                    }
                } else {
                    smoothSnapTo(getSelected().toFloat())
                }
                vt?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 从当前位置平滑吸附到整数刻度 */
    private fun smoothSnapTo(target: Float) {
        val t = if (loop) target else target.coerceIn(0f, maxScroll())
        val curPx = (scrollY * itemHeight).toInt()
        val targetPx = (t * itemHeight).toInt()
        if (targetPx == curPx) {
            normalizeScroll()
            notifySelection()
        } else {
            scroller.startScroll(0, curPx, 0, targetPx - curPx, 180)
        }
        invalidate()
    }

    /** onDraw 复用的中心高亮矩形 */
    private val centerBarRect = RectF()

    /** 复用同一个字高度量对象：paint.fontMetrics 每次调用都会新建 */
    private val rowMetrics = android.graphics.Paint.FontMetrics()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val centerY = height / 2f
        val half = visibleCount / 2

        // 中心高亮胶囊：整行淡冷灰台阶，柔和圆角
        val barTop = centerY - itemHeight / 2f
        // 复用矩形：滚轮滚动时每帧都会走到这里，避免持续产生垃圾对象
        centerBarRect.set(4f * density, barTop, width - 4f * density, barTop + itemHeight)
        val r = 12f * density
        canvas.drawRoundRect(centerBarRect, r, r, centerBarPaint)

        if (items.isEmpty()) return
        val base = scrollY

        // 循环模式绘制中心附近的虚拟行（含首尾相接的项）；非循环绘制真实下标范围
        val from: Int
        val to: Int
        if (loop) {
            val center = base.roundToInt()
            from = center - half - 1
            to = center + half + 1
        } else {
            from = 0
            to = items.size - 1
        }

        for (row in from..to) {
            val offset = row - base
            if (offset < -half - 1 || offset > half + 1) continue
            val idx = if (loop) wrapIndex(row) else row
            if (idx !in items.indices) continue
            val y = centerY + offset * itemHeight
            val dist = abs(offset)
            val alpha = when {
                dist < 0.5f -> 255
                dist >= half + 1f -> 0
                else -> (255 * (1f - (dist - 0.5f) / (half + 0.5f))).toInt().coerceIn(0, 255)
            }
            val paint = if (dist < 0.5f) selectedPaint else textPaint
            // 颜色里已含 alpha，不再单独设 paint.alpha（省一次状态切换）
            paint.color = if (dist < 0.5f) selectedColor
                else (normalColor and 0x00FFFFFF) or (alpha shl 24)
            // 复用同一个 FontMetrics：paint.fontMetrics 每次都会新建对象
            paint.getFontMetrics(rowMetrics)
            val baseline = y - (rowMetrics.ascent + rowMetrics.descent) / 2f
            canvas.drawText(items[idx], width / 2f, baseline, paint)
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
