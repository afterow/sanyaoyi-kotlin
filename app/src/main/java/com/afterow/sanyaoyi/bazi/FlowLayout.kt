package com.afterow.sanyaoyi.bazi

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/**
 * 简易流式布局：子视图按行排列，放不下自动换行。
 * 用于神煞总览这类「一组成语式短标签」的排布，避免中文在词组中间断行。
 */
class FlowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    var horizontalGap: Int = 0
    var verticalGap: Int = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxWidth = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        var rowWidth = 0
        var rowHeight = 0
        var totalHeight = 0
        var widest = 0

        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == GONE) continue
            measureChild(child, widthMeasureSpec, heightMeasureSpec)
            val childWidth = child.measuredWidth
            val childHeight = child.measuredHeight
            if (rowWidth > 0 && rowWidth + horizontalGap + childWidth > maxWidth) {
                widest = maxOf(widest, rowWidth)
                totalHeight += rowHeight + verticalGap
                rowWidth = childWidth
                rowHeight = childHeight
            } else {
                rowWidth += if (rowWidth == 0) childWidth else horizontalGap + childWidth
                rowHeight = maxOf(rowHeight, childHeight)
            }
        }
        widest = maxOf(widest, rowWidth)
        totalHeight += rowHeight

        setMeasuredDimension(
            resolveSize(widest + paddingLeft + paddingRight, widthMeasureSpec),
            resolveSize(totalHeight + paddingTop + paddingBottom, heightMeasureSpec)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val maxWidth = width - paddingLeft - paddingRight
        var x = paddingLeft
        var y = paddingTop
        var rowHeight = 0

        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == GONE) continue
            val childWidth = child.measuredWidth
            val childHeight = child.measuredHeight
            if (x > paddingLeft && x + childWidth > paddingLeft + maxWidth) {
                x = paddingLeft
                y += rowHeight + verticalGap
                rowHeight = 0
            }
            child.layout(x, y, x + childWidth, y + childHeight)
            x += childWidth + horizontalGap
            rowHeight = maxOf(rowHeight, childHeight)
        }
    }
}