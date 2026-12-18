package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.media.AudioManager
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
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 竖直滚轮选择器（仿问真时间选择）：中心高亮胶囊 + 上下渐隐，支持拖动与惯性滚动。
 * 非循环：滚到首尾停止。中心始终对齐一个 item。
 *
 * 手感：像转动机械刻度盘——
 * - 棘爪卡位（detent）：连续位移经 smoothstep 映射到刻度，刻度处"粘住"、格间中点"滑过脊"，
 *   形成一格一格的段落阻力；拖动与惯性滚动都生效。
 * - 每越过一格触发一次短促锐利的"咔哒"振动。
 * - 越界橡皮筋阻尼，松手按甩动速度惯性滚动并吸附到刻度。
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
    /** 是否开启跨格"嗒"声反馈 */
    var soundEnabled = true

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

    // —— 振动器 / 音频（兼容新旧 API）——
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    /** 越格"咔哒"：满强度、双脉冲波形，明确可感知 */
    private fun tickHaptic() {
        if (!hapticEnabled) return
        val v = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 强脉冲(满振幅) + 短暂间隔 + 弱脉冲，形成"咔—哒"的机械落位感
            v.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 22, 18, 14),
                    intArrayOf(0, 255, 0, 170),
                    -1
                )
            )
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(30)
        }
    }

    /** 越格"嗒"声：用系统点击音，无需音频资源 */
    private fun tickSound() {
        if (!soundEnabled) return
        audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK)
    }

    /** 越格反馈 = 震动 + 声音 */
    private fun tickFeedback() {
        tickHaptic()
        tickSound()
    }

    /** 停稳落位反馈：比越格更重的一下，明确告诉用户"已选中" */
    private fun settleFeedback() {
        if (hapticEnabled) {
            val v = vibrator
            if (v != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(45, 255))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(45)
                }
            }
        }
        tickSound()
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
        scrollY = selectedIndex.coerceIn(0, maxOf(0, items.size - 1)).toFloat()
        dragRaw = scrollY
        lastNotified = -1
        lastHapticIndex = scrollY.roundToInt()
        invalidate()
    }

    fun setSelected(index: Int, smooth: Boolean = false) {
        val target = index.coerceIn(0, maxOf(0, items.size - 1)).toFloat()
        if (smooth) {
            scroller.startScroll(0, (scrollY * itemHeight).toInt(), 0,
                ((target - scrollY) * itemHeight).toInt(), 300)
        } else {
            scrollY = target
            dragRaw = target
        }
        invalidate()
    }

    fun getSelected(): Int = scrollY.roundToInt().coerceIn(0, maxOf(0, items.size - 1))

    /** 本次手势是否曾启动滚动动画（用于在停稳瞬间触发一次落位反馈） */
    private var wasScrolling = false

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            wasScrolling = true
            // 惯性也走棘爪映射，于是快速滑过时刻度一格格"咔哒"闪过
            val rows = scroller.currY / itemHeight
            scrollY = detent(rows)
            constrainScroll()
            maybeHapticAt(rows)
            invalidate()
            postInvalidate()
        } else {
            // 滚动动画刚结束的那一帧：通知选中 + 一次更重的落位反馈
            if (wasScrolling && !dragging) {
                wasScrolling = false
                notifySelection()
                settleFeedback()
            }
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

    /**
     * 每跨过一个刻度触发一次振动。
     * 依据传入的"连续行位置"（手指位移或惯性位置）判断，而不是 detent 粘滞后的
     * 显示位置——这样即使卡位把视觉粘住，手指一跨过整格仍会立刻咔哒一下。
     */
    private fun maybeHapticAt(rows: Float) {
        val idx = rows.roundToInt().coerceIn(0, maxOf(0, items.size - 1))
        if (idx != lastHapticIndex) {
            lastHapticIndex = idx
            tickFeedback()
        }
    }

    private var lastTouchY = 0f
    private var downY = 0f
    private var dragging = false
    private var velocityTracker: VelocityTracker? = null

    /** 手指连续位移累积（行），再经 detent 映射得到带卡位的显示位置 */
    private var dragRaw = 0f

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
                wasScrolling = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = event.y - lastTouchY
                dragRaw -= dy / itemHeight
                scrollY = rubberBand(detent(dragRaw))
                constrainScroll()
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
                    var target = (getSelected().toFloat() + flingRows).coerceIn(0f, maxScroll())
                    val totalDy = event.y - downY
                    if (abs(totalDy) < itemHeight * 0.35f && abs(vPx) < 400f) {
                        target = getSelected().toFloat()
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
        val t = target.coerceIn(0f, maxScroll())
        val curPx = (scrollY * itemHeight).toInt()
        val targetPx = (t * itemHeight).toInt()
        if (targetPx == curPx) {
            // 无需动画：本帧即停稳，直接给一次落位反馈
            notifySelection()
            settleFeedback()
        } else {
            scroller.startScroll(0, curPx, 0, targetPx - curPx, 180)
            invalidate()
        }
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
