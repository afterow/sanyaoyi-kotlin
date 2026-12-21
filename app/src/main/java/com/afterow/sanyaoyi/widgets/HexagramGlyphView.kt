package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.utils.YaoOrder

/**
 * 墨简风卦象小图：以横线绘制每一爻（阳爻整线、阴爻断线），动爻用朱砂色。
 *
 * 用于「我的卦例」列表，风格对标卦记 App 的六爻符号。本应用为三爻卦，
 * [lines] 通常为 3 位（从下往上：初、中、上），但组件支持任意爻数。
 */
class HexagramGlyphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /** 阴阳：1 为阳爻（整线），0 为阴爻（断线），从下往上 */
    var lines: List<Int> = emptyList()
        set(value) {
            field = value
            changingFlags = BooleanArray(value.size) { it in changing }
            updateAccessibility()
            invalidate()
        }

    /** 动爻位置索引，从下往上（0 = 初爻）。命中的爻用朱砂色 */
    var changing: List<Int> = emptyList()
        set(value) {
            field = value
            // 判词绘制每帧都要问「这一爻是不是动爻」，先摊平成布尔数组，省掉每帧的 contains 扫描
            changingFlags = BooleanArray(lines.size.coerceAtLeast(value.maxOrNull()?.plus(1) ?: 0)) { it in value }
            updateAccessibility()
            invalidate()
        }

    /** [changing] 的摊平结果，下标即爻位，onDraw 直接查 */
    private var changingFlags = BooleanArray(0)

    /**
     * 是否可点击切换爻的阴阳（默认 false，不影响列表/详情等只读场景）。
     * 开启后点击某一行会翻转该爻，并通过 [onLineToggled] 回调。
     */
    var editable: Boolean = false
        set(value) {
            field = value
            isClickable = value
            isFocusable = value
        }

    /**
     * 点击某爻后的回调。
     *
     * 参数 [dataIndex] 是**数据索引**（从下往上，0 = 初爻），不是屏幕行号。
     * 控件内部已用 [YaoOrder] 完成「屏幕从上往下 → 数据从下往上」的转换，
     * 调用方拿到即可直接用于 lines 列表 / 传参，不必再反转。
     */
    var onLineToggled: ((dataIndex: Int) -> Unit)? = null

    init {
        // 卦象由 onDraw 绘制，TalkBack 默认读不到；声明为可访问并动态生成描述
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        updateAccessibility()
    }

    /** 生成 TalkBack 可读描述：从下往上逐爻读阴阳，并标注动爻位置 */
    private fun updateAccessibility() {
        if (lines.isEmpty()) {
            contentDescription = "卦象"
            return
        }
        val names = listOf("初", "二", "三", "四", "五", "上")
        val sb = StringBuilder("卦象，从下往上：")
        lines.forEachIndexed { i, yao ->
            if (i > 0) sb.append("，")
            val pos = names.getOrElse(i) { "第${i + 1}爻" }
            sb.append(pos).append(if (yao == 1) "阳爻" else "阴爻")
            if (changing.contains(i)) sb.append("（动爻）")
        }
        contentDescription = sb.toString()
    }

    // 跟随主题：日间墨黑+朱砂，夜间自动切浅墨+浅朱砂（与列表文字同色系）
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AppColors.c(R.color.bazi_ink)
        style = Paint.Style.FILL
    }
    private val zhuPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AppColors.c(R.color.bazi_red)
        style = Paint.Style.FILL
    }

    /** onDraw 复用的矩形，避免列表滚动时每帧 new RectF */
    private val barRect = RectF()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // 主题切换后 Activity 重建会重新构造本 View；此处再取一次确保颜色与当前主题一致
        inkPaint.color = AppColors.c(R.color.bazi_ink)
        zhuPaint.color = AppColors.c(R.color.bazi_red)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = lines.size
        if (n == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = w * 0.06f
        val padR = w * 0.06f
        val rowH = h / n
        val barH = (rowH * 0.13f).coerceAtLeast(1.5f)
        val gapHalf = w * 0.10f // 阴爻中间断口的一半

        // 从上往下绘制：lines 的最后一项（上爻）显示在最顶部
        for (i in n - 1 downTo 0) {
            val visualRow = n - 1 - i
            val cy = rowH * visualRow + rowH / 2f
            val paint = if (i < changingFlags.size && changingFlags[i]) zhuPaint else inkPaint
            val top = cy - barH / 2f
            val bottom = cy + barH / 2f
            if (lines[i] == 1) {
                barRect.set(padL, top, w - padR, bottom)
                canvas.drawRect(barRect, paint)
            } else {
                barRect.set(padL, top, w / 2f - gapHalf, bottom)
                canvas.drawRect(barRect, paint)
                barRect.set(w / 2f + gapHalf, top, w - padR, bottom)
                canvas.drawRect(barRect, paint)
            }
        }
    }

    /**
     * 切换指定**数据索引**的爻阴阳（点击与测试共用入口）。
     * 翻转后 lines 即为最新状态，调用方直接读取即可，无需再处理方向。
     */
    fun toggleLine(dataIndex: Int) {
        if (dataIndex !in lines.indices) return
        lines = lines.toMutableList().also { it[dataIndex] = if (it[dataIndex] == 1) 0 else 1 }
        onLineToggled?.invoke(dataIndex)
    }

    /** 自定义视图需显式覆盖 performClick，才能让无障碍服务把它当可点击控件 */
    override fun performClick(): Boolean = super.performClick()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!editable) return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_UP && lines.isNotEmpty()) {
            // 与 onDraw 同一套行高算法：屏幕第 0 行在最上，对应数据中最上那一爻
            val rowH = height.toFloat() / lines.size
            val screenRow = (event.y / rowH).toInt().coerceIn(0, lines.size - 1)
            // 唯一的方向转换点：屏幕行号 → 数据索引
            toggleLine(YaoOrder.screenRowToDataIndex(screenRow, lines.size))
            performClick()
            return true
        }
        return super.onTouchEvent(event)
    }
}
