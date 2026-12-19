package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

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
        set(value) { field = value; updateAccessibility(); invalidate() }

    /** 动爻位置索引，从下往上（0 = 初爻）。命中的爻用朱砂色 */
    var changing: List<Int> = emptyList()
        set(value) { field = value; updateAccessibility(); invalidate() }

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
            val paint = if (changing.contains(i)) zhuPaint else inkPaint
            val top = cy - barH / 2f
            val bottom = cy + barH / 2f
            if (lines[i] == 1) {
                canvas.drawRect(RectF(padL, top, w - padR, bottom), paint)
            } else {
                canvas.drawRect(RectF(padL, top, w / 2f - gapHalf, bottom), paint)
                canvas.drawRect(RectF(w / 2f + gapHalf, top, w - padR, bottom), paint)
            }
        }
    }
}
