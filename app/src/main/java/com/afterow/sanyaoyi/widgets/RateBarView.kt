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
 * 应验率条：一条浅色轨道 + 一段按比例填充的强调色。
 *
 * 只画比例、不画文字，标签与数字由外部行布局排，这样同一根条在
 * 「按起卦方式」「按时辰」「本卦榜」三处可以复用而不用带三套文案规则。
 */
class RateBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** 0..1；0 表示没有已结论样本，此时只画轨道 */
    private var fraction = 0f

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AppColors.c(R.color.app_sep) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AppColors.c(R.color.app_accent) }
    private val rect = RectF()

    fun setFraction(value: Float) {
        fraction = value.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val radius = h / 2f
        rect.set(0f, 0f, width.toFloat(), h)
        canvas.drawRoundRect(rect, radius, radius, track)
        if (fraction > 0f) {
            rect.set(0f, 0f, width * fraction, h)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
    }
}
