package com.afterow.sanyaoyi.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import com.afterow.sanyaoyi.R

/**
 * 圆角图片：用 clipPath 把自身裁成圆角，
 * 不依赖父容器 clipToOutline，也不依赖 ShapeableImageView 的图层处理，
 * 在软件渲染（Robolectric）与真机上表现一致。
 */
class RoundedImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val path = Path()
    private val rect = RectF()

    /** XML 可用 app:rivCornerRadius 指定，默认 22dp */
    var cornerRadius: Float = 22f * resources.displayMetrics.density
        set(value) {
            field = value
            invalidate()
        }

    init {
        // TypedArray 要到 API 31 才实现 AutoCloseable，minSdk 30 上用 use{} 会在真机上崩，
        // 因此显式 try/finally 回收
        val ta = context.obtainStyledAttributes(attrs, R.styleable.RoundedImageView)
        try {
            cornerRadius = ta.getDimension(R.styleable.RoundedImageView_rivCornerRadius, cornerRadius)
        } finally {
            ta.recycle()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val r = cornerRadius
        if (r <= 0f || width == 0 || height == 0) {
            super.onDraw(canvas)
            return
        }
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        path.reset()
        path.addRoundRect(rect, r, r, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        super.onDraw(canvas)
        canvas.restoreToCount(save)
    }
}
