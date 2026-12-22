package com.afterow.sanyaoyi.bazi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.floor

/**
 * 专业细盘里的「大运时间轴」：一条细轴串起十步大运，可以左右滑动或点按切换。
 *
 * 刻意压低存在感：1px 细线 + 小圆点 + 一行干支小字，不铺底色、不占卡片；
 * 起始年/岁数交给下方大运卡片显示，轴上不重复，避免和卡片顶部文字挤在一起。
 *
 * 当前位置只用**一枚**金色圆点表达：它不钉在步骤中心，而是按所选流年在该步十年里的位置
 * （`(selectedYear - node.year + 0.5) / 10`）沿轴滑动。旧版是「步骤上的圆环 + 一根流年竖线」
 * 两个图形叠在一起，同年同列时互相穿插很难看；合并成一枚会走的点之后，滑动时它跟着走，
 * 既表达了「第几步」，也表达了「这一步走到第几年」。
 *
 * 交互：手指按下拖动时连续回调 [onPick]，点按则选中按下位置那一步。
 */
class FortuneTimelineView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    /** 一步大运：干支、起始年、起始岁 */
    data class Node(val gz: String, val year: Int, val age: Int)

    var onPick: (Int) -> Unit = {}

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    private var nodes: List<Node> = emptyList()
    private var current = -1
    private var selectedYear = -1

    /** 轴左边要空出几格：大运行里起运前会有一格「小运」，轴得让出同样的宽度才能和卡片对齐 */
    private var leadCells = 0

    /** 单格宽度（= 下方大运卡片的实测宽度）；由宿主回填，保证干支与卡片一一对齐 */
    var cellWidthPx = 0
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    private var ink = Color.BLACK
    private var ink2 = Color.GRAY
    private var ink3 = Color.LTGRAY
    private var sep = Color.LTGRAY
    private var gold = Color.GRAY

    private val normalSerif = Typeface.create("serif", Typeface.NORMAL)
    private val boldSerif = Typeface.create("serif", Typeface.BOLD)

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dp(0.8f)
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gzPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(11f)
        typeface = normalSerif
    }

    /** 轴线纵位置：上方留出滑动手势余量，下方放一行干支小字 */
    private val axisY = dp(9f)
    private val textOffset = dp(16.5f)

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var lastScrubbed = -1

    init {
        isClickable = true
        contentDescription = "大运时间轴，左右滑动或点按切换大运"
    }

    fun bind(
        nodes: List<Node>,
        current: Int,
        selectedYear: Int,
        ink: Int,
        ink2: Int,
        ink3: Int,
        sep: Int,
        gold: Int,
        leadCells: Int = 0
    ) {
        this.nodes = nodes
        this.current = current
        this.selectedYear = selectedYear
        this.leadCells = leadCells
        this.ink = ink
        this.ink2 = ink2
        this.ink3 = ink3
        this.sep = sep
        this.gold = gold
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // 宽度按单格宽 × 格数算，和下方大运卡片同宽同起点，干支才能一一对齐
        val cells = nodes.size + leadCells
        val w = if (cellWidthPx > 0 && cells > 0) {
            cellWidthPx * cells + paddingLeft + paddingRight
        } else {
            MeasureSpec.getSize(widthMeasureSpec)
        }
        val h = (axisY + dp(20f)).toInt() + paddingTop + paddingBottom
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec))
    }

    /** 单格宽：优先用宿主给的大运卡片宽，保证干支正对卡片；没给时退化成均分 */
    private fun stepOf(inner: Float): Float = when {
        nodes.isEmpty() -> 0f
        cellWidthPx > 0 -> cellWidthPx.toFloat()
        else -> inner / (nodes.size + leadCells)
    }

    private fun centerX(i: Int, inner: Float, step: Float): Float =
        paddingLeft + step * (leadCells + i + 0.5f)

    /** 当前点在轴上的位置：按所选流年在该步十年内的比例落点；未选流年时居中 */
    private fun markerX(inner: Float, step: Float): Float {
        if (current !in nodes.indices) return -1f
        val node = nodes[current]
        // 所选流年落在本步之外（如还在起运前）时居中显示，不贴到格子边上
        val frac = if (selectedYear in node.year until node.year + 10) {
            ((selectedYear - node.year + 0.5f) / 10f).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        return centerX(current, inner, step) + (frac - 0.5f) * step
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = nodes.size
        if (n == 0) return
        val inner = (width - paddingLeft - paddingRight).toFloat()
        val step = stepOf(inner)
        val cy = paddingTop + axisY
        val x0 = centerX(0, inner, step) - step * 0.5f
        val xn = centerX(n - 1, inner, step) + step * 0.5f
        val mx = markerX(inner, step)

        // 整条细轴：未走的部分几乎融进底色
        linePaint.strokeWidth = dp(0.8f)
        linePaint.color = sep
        canvas.drawLine(x0, cy, xn, cy, linePaint)

        for (i in 0 until n) {
            if (i == current) continue      // 当前步由那枚金色圆点表示
            val x = centerX(i, inner, step)
            if (i < current) {
                dotPaint.style = Paint.Style.FILL
                dotPaint.color = ink3
                canvas.drawCircle(x, cy, dp(1.6f), dotPaint)
            } else {
                dotPaint.style = Paint.Style.STROKE
                dotPaint.strokeWidth = dp(0.9f)
                dotPaint.color = sep
                canvas.drawCircle(x, cy, dp(1.8f), dotPaint)
            }
        }

        // 当前位置：一处淡金晕 + 一枚实心金点，全图唯一带颜色的地方
        if (mx > 0f) {
            dotPaint.style = Paint.Style.STROKE
            dotPaint.strokeWidth = dp(1f)
            dotPaint.color = gold
            dotPaint.alpha = 70
            canvas.drawCircle(mx, cy, dp(4.6f), dotPaint)
            dotPaint.alpha = 255
            dotPaint.style = Paint.Style.FILL
            canvas.drawCircle(mx, cy, dp(2f), dotPaint)
        }

        for (i in 0 until n) {
            gzPaint.color = when {
                i == current -> ink
                i < current -> ink3
                else -> ink2
            }
            gzPaint.typeface = if (i == current) boldSerif else normalSerif
            canvas.drawText(nodes[i].gz, centerX(i, inner, step), cy + textOffset, gzPaint)
        }
    }

    private fun indexAt(x: Float): Int {
        val inner = (width - paddingLeft - paddingRight).toFloat()
        val step = stepOf(inner)
        if (step <= 0f || nodes.isEmpty()) return -1
        val cell = floor((x - paddingLeft) / step).toInt() - leadCells
        return cell.coerceIn(0, nodes.lastIndex)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (nodes.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragging = false
                lastScrubbed = indexAt(event.x)
                isPressed = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!dragging && abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    val i = indexAt(event.x)
                    if (i >= 0 && i != lastScrubbed) {
                        lastScrubbed = i
                        onPick(i)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                isPressed = false
                if (!dragging) {
                    val i = indexAt(event.x)
                    if (i in nodes.indices) {
                        performClick()
                        if (i != current) onPick(i)
                    }
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
