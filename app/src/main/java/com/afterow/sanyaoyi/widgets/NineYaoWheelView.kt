package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 九爻「洛书圆图」，按《三才八阵指迷录补注》的书页样式画：
 * 上半是外圆为界、内画井字格的九区圆图，每格两行——第一行「位名 + 顺逆符号」，
 * 第二行爻线，整体落在格心，名、线、符都不压格线、不出圆；
 * 下半是书里圆图旁那一列九爻——「位名、爻线、符号、判词」，自上而下天九到地一。
 *
 * 圆图区位与方框盘、洛书完全一致（上南下北、左东右西）：
 * ```
 * 利4 │ 权9 │ 运2
 * ────┼─────┼────
 * 势3 │ 主5 │ 时7
 * ────┼─────┼────
 * 威8 │ 产1 │ 功6
 * ```
 * 爻线与 ○（顺）/ ╳（逆）/ ⊕（逆而可化）全部用线段与圆几何绘制，不依赖字体里的
 * ━ ○ ╳ ⊕ 字形（这些字符在回退字体里会错位），取色规则与方框盘共用。
 */
class NineYaoWheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /** 顺逆符号：顺 ○、逆 ╳、逆而可化 ⊕，主爻写动/静 */
    enum class Symbol { SHUN, NI, HUA, DONG, JING }

    /**
     * 单个爻位，与 [com.afterow.sanyaoyi.utils.NineYaoCalculator.Position] 一一对应。
     * [name] 九义（权/威/产/功/运/利/时/势/主），[head] 位名（天九…），
     * [verdict] 判词（得权/失时可化/刚·动…），列在下方九爻列里。
     */
    data class Cell(
        val number: Int,     // 洛书数 1..9
        val name: String,    // 九义，如「权」
        val head: String,    // 位名，如「天九」
        val yang: Boolean,   // 阳爻整线、阴爻断线
        val symbol: Symbol,
        val verdict: String, // 判词，如「得权」「失时可化」「刚·动」
        val color: Int,      // 字、爻线与符号色
        /** 克此位的两位（九义名，如「运、利」）；只给顺爻标，主爻留空 */
        val keBy: String = ""
    )

    var cells: List<Cell> = emptyList()
        set(value) {
            field = value
            // 绘制顺序（天九到地一）在赋值时排一次，onDraw 直接复用，避免每帧新建列表
            val sorted = value.sortedByDescending { it.number }
            ordered = sorted
            // 「运克」这类后缀每帧都要画，预先拼好，onDraw 只做 drawText
            orderedKeText = sorted.map { if (it.keBy.isEmpty()) "" else it.keBy + "克" }
            // 位名要转成「天九」这种汉字写法，转换也提前做，onDraw 不再拼字符串
            orderedHead = sorted.map { classicNumeral(it.head) }
            contentDescription = sorted.joinToString("；") {
                "${it.head}${if (it.yang) "阳爻" else "阴爻"}${it.verdict}"
            }
            requestLayout()
            invalidate()
        }

    /** 九爻列自上而下的绘制顺序（天九→地一），随 [cells] 更新 */
    private var ordered: List<Cell> = emptyList()

    /** 当前被按住的位（洛书数），0 表示没有；用于抚盘时给格心垫一层淡底 */
    var pressedNumber: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * 屏幕坐标命中的洛书数，未命中返回 0。
     * 圆图只用上半（side 见方），下半的九爻列不参与命中，避免按住文字也弹释义。
     */
    fun cellNumberAt(xScreen: Float, yScreen: Float): Int {
        if (cells.isEmpty() || width == 0 || height == 0) return 0
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        return cellNumberAtLocal(xScreen - loc[0], yScreen - loc[1])
    }

    /**
     * 命中位的屏幕矩形（格心外扩 [CELL_BOX] 个半径），未命中返回 null。
     * 释义卡据此贴在格子外侧，不压住被按住的那一格。
     */
    fun cellRectAt(xScreen: Float, yScreen: Float): RectF? {
        val number = cellNumberAt(xScreen, yScreen)
        if (number == 0) return null
        val slot = SPOT[number] ?: return null
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val side = min(width.toFloat(), dp(WHEEL_MAX))
        val radius = side / 2f - dp(8f)
        val cx = loc[0] + width / 2f + slot.x * radius
        val cy = loc[1] + side / 2f + slot.y * radius
        val half = radius * CELL_BOX
        return RectF(cx - half, cy - half, cx + half, cy + half)
    }

    /** 圆盘半径（视图坐标），尚未测量时返回 0 */
    fun wheelRadius(): Float {
        if (width == 0) return 0f
        val side = min(width.toFloat(), dp(WHEEL_MAX))
        return (side / 2f - dp(8f)).coerceAtLeast(0f)
    }

    /** 圆盘中心（视图坐标） */
    fun wheelCenter(out: PointF): PointF {
        val side = min(width.toFloat(), dp(WHEEL_MAX))
        out.set(width / 2f, side / 2f)
        return out
    }

    /** 某位的格心（视图坐标），未知位返回 null */
    fun slotCenter(number: Int, out: PointF): PointF? {
        val slot = SPOT[number] ?: return null
        val radius = wheelRadius()
        val cx = width / 2f
        val side = min(width.toFloat(), dp(WHEEL_MAX))
        out.set(cx + slot.x * radius, side / 2f + slot.y * radius)
        return out
    }

    /** 视图内坐标命中：取最近的格心，超出格半径 30% 视为空档 */
    internal fun cellNumberAtLocal(x: Float, y: Float): Int {
        val side = min(width.toFloat(), dp(WHEEL_MAX))
        val radius = side / 2f - dp(8f)
        if (radius <= 0f || y > side) return 0
        val cx = width / 2f
        val cy = side / 2f
        val limit = radius * HIT_RADIUS
        var best = 0
        var bestDistance = Float.MAX_VALUE
        SPOT.forEach { (number, slot) ->
            val dx = x - (cx + slot.x * radius)
            val dy = y - (cy + slot.y * radius)
            val distance = sqrt(dx * dx + dy * dy)
            if (distance <= limit && distance < bestDistance) {
                best = number
                bestDistance = distance
            }
        }
        return best
    }

    /** 与 [ordered] 同序的克制后缀文案，空串表示该爻无克制关系 */
    private var orderedKeText: List<String> = emptyList()

    /** 与 [ordered] 同序的位名汉字写法（天九、雷八…） */
    private var orderedHead: List<String> = emptyList()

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
        // 上半圆图（正方）+ 下半九爻列（九行）
        val circleSide = min(width, dp(WHEEL_MAX).toInt())
        setMeasuredDimension(width, circleSide + listHeight())
    }

    private fun listHeight(): Int = (dp(ROW_HEIGHT) * ROWS).toInt() + dp(16f).toInt()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        if (w <= 0f) return
        val side = min(w, dp(WHEEL_MAX))
        drawWheel(canvas, side)
        drawList(canvas, side, w)
    }

    // ================= 上半：圆形九区盘 =================

    private fun drawWheel(canvas: Canvas, side: Float) {
        val cx = width / 2f
        val cy = side / 2f
        val radius = side / 2f - dp(8f)
        if (radius <= 0f) return

        // 盘面线条：淡金细线，比方框盘边框更轻，不抢爻象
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

        // 抚盘高亮：命中那一刻在格心垫一层极淡的强调色圆底，不遮爻象；
        // 用主题强调色而不是格内文字色，顺爻的黑字若拿来填底会糊成灰块
        if (pressedNumber > 0) {
            SPOT[pressedNumber]?.let { slot ->
                fill.style = Paint.Style.FILL
                fill.color = AppColors.c(R.color.app_accent)
                fill.alpha = 34
                canvas.drawCircle(cx + slot.x * radius, cy + slot.y * radius, radius * 0.20f, fill)
                fill.alpha = 255
            }
        }

        cells.forEach { cell ->
            val slot = SPOT[cell.number] ?: return@forEach
            NineYaoGlyph.drawCell(
                canvas, cell,
                cx + slot.x * radius, cy + slot.y * radius,
                radius, slot.scale, slot.flip
            )
        }
    }

    // ================= 下半：九爻列 =================

    /** 与书页左侧那一列同构：位名 → 爻线 → 符号 → 判词，自上而下天九到地一 */
    /** 九爻列画到任意画布上（换盘形变时由覆盖层调用，位置与自身一致，接续不跳） */
    internal fun drawListOn(canvas: Canvas, alpha: Int) {
        if (cells.isEmpty() || width == 0) return
        val side = min(width.toFloat(), dp(WHEEL_MAX))
        drawList(canvas, side, width.toFloat(), alpha)
    }

    private fun drawList(canvas: Canvas, top: Float, w: Float, alpha: Int = 255) {
        val rowH = dp(ROW_HEIGHT)
        val nameRight = w * 0.39f
        val barCenter = w * 0.50f
        val barHalf = w * 0.07f
        val markCenter = w * 0.615f
        val verdictLeft = w * 0.68f
        val barHalfHeight = dp(1.4f)
        val headSize = dp(13f)
        val verdictSize = dp(13f)
        val keSize = dp(10.5f)
        val keGap = dp(5f)
        val notch = barHalf * 0.25f

        // 判词宽度只在换行高/字号时才变，先在循环外量好，循环内不再 measureText
        text.typeface = Typeface.DEFAULT
        text.textSize = verdictSize
        text.textAlign = Paint.Align.LEFT
        val verdictWidths = FloatArray(ordered.size)
        for (i in ordered.indices) verdictWidths[i] = text.measureText(ordered[i].verdict)

        for (index in ordered.indices) {
            val cell = ordered[index]
            val rowTop = top + dp(14f) + rowH * index
            val baseline = rowTop + rowH * 0.66f
            val centerY = rowTop + rowH * 0.50f

            text.color = cell.color
            text.alpha = 200 * alpha / 255
            text.textSize = headSize
            text.textAlign = Paint.Align.RIGHT
            canvas.drawText(orderedHead.getOrElse(index) { cell.head }, nameRight, baseline, text)

            // 爻线：阳爻整条；阴爻中分两段
            fill.color = cell.color
            fill.alpha = alpha
            if (cell.yang) {
                canvas.drawRect(barCenter - barHalf, centerY - barHalfHeight, barCenter + barHalf, centerY + barHalfHeight, fill)
            } else {
                canvas.drawRect(barCenter - barHalf, centerY - barHalfHeight, barCenter - notch / 2f, centerY + barHalfHeight, fill)
                canvas.drawRect(barCenter + notch / 2f, centerY - barHalfHeight, barCenter + barHalf, centerY + barHalfHeight, fill)
            }

            NineYaoGlyph.drawMark(canvas, cell.symbol, cell.color, markCenter, centerY, dp(4.4f), dp(11f), alpha)

            text.alpha = alpha
            text.textAlign = Paint.Align.LEFT
            text.textSize = verdictSize
            canvas.drawText(cell.verdict, verdictLeft, baseline, text)

            // 顺爻若被邻位所克，判词后补一条淡色批注，如「得权　运、利克」（书中原样）
            val keText = orderedKeText.getOrElse(index) { "" }
            if (keText.isNotEmpty()) {
                text.textSize = keSize
                text.alpha = 150 * alpha / 255
                canvas.drawText(keText, verdictLeft + verdictWidths[index] + keGap, baseline, text)
            }
        }

        text.alpha = 255
        text.textAlign = Paint.Align.CENTER
        fill.alpha = 255
    }

    /** 位名里的阿拉伯数字换成汉字：书页写「天九」而非「天9」 */
    private fun classicNumeral(head: String): String = buildString {
        head.forEach { c -> if (c in '1'..'9') append("一二三四五六七八九"[c - '1']) else append(c) }
    }

    internal companion object {
        /** 圆图最大边长（dp）：屏再宽也不把盘撑大，留白给九爻列 */
        const val WHEEL_MAX = 340f

        /** 命中半径（相对半径）：格心 30% 半径内算按在该位上 */
        const val HIT_RADIUS = 0.30f

        /** 释义卡锚点框的半径（相对半径）：把名、符号、爻线包进去 */
        const val CELL_BOX = 0.26f

        /** 井字弦到圆心的距离（相对半径），与书中中宫约三分之一直径的比例相合 */
        const val CHORD = 0.36f

        /** 九爻列的行高与行数 */
        const val ROW_HEIGHT = 22f
        const val ROWS = 9

        /** 一位的格心（相对半径，y 向下）：按井字格九区取各格中心 */
        data class Slot(val x: Float, val y: Float, val scale: Float, val flip: Boolean = false)

        val SPOT: Map<Int, Slot> = mapOf(
            // 四正：上格权9、下格产1、左格势3、右格时7
            9 to Slot(0f, -0.52f, 1f, flip = false),
            1 to Slot(0f, 0.52f, 1f, flip = true),
            3 to Slot(-0.52f, 0f, 1f, flip = false),
            7 to Slot(0.52f, 0f, 1f, flip = false),
            // 四隅
            4 to Slot(-0.52f, -0.52f, 1f, flip = false),
            2 to Slot(0.52f, -0.52f, 1f, flip = false),
            8 to Slot(-0.52f, 0.52f, 1f, flip = true),
            6 to Slot(0.52f, 0.52f, 1f, flip = true),
            // 中宫：主、爻线、动静，独占一格略放大
            5 to Slot(0f, 0f, 1.12f, flip = false)
        )
    }
}
