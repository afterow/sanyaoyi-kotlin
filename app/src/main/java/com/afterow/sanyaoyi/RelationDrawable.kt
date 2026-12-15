package com.afterow.sanyaoyi

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import com.afterow.sanyaoyi.utils.GanZhiRelation

/**
 * 八字排盘表格的「干支关系连线」绘制层。
 *
 * 门形折线连接两列，中间空心圆形徽章（底色 + 彩色描边 + 彩色字）标注关系
 * （克/冲/害/合/刑/生）。六种关系的色相刻意拉开，避免相邻关系混淆；
 * 「生」额外画方向箭头。作为天干行 / 地支行 Row 的 background。
 *
 * 分层：共享柱子的多条线会被分配到不同高度（lane），避免垂直下垂段重合、
 * 徽章挤成一条直线；列区间不相交的线可共用同一高度。
 *
 * @param above true=线画在行顶部（天干行），false=画在行底部（地支行）
 */
class RelationDrawable(
    private val columnCount: Int,
    private val labelWidthPx: Int,
    links: List<GanZhiRelation.Link>,
    private val density: Float,
    val above: Boolean = true,
    private val dark: Boolean = false,
    /** 可见关系类型（徽章字）；为空集合表示全部隐藏。默认全部显示，主表调用不受影响。 */
    visibleKinds: Set<String> = ALL_KINDS
) : Drawable() {

    private val radius = 11f * density       // 徽章半径
    private val drop = 11f * density         // 门形两端下垂高度
    private val edgeGap = 2f * density       // 最外层徽章距行边缘
    private val laneGap = 22f * density      // 相邻层之间的高度差

    /** 按类型过滤后实际参与绘制的连线；半合徽章字同为「合」 */
    private val links: List<GanZhiRelation.Link> =
        links.filter { it.kind.label in visibleKinds }

    /** 每条 link 所属的层（0 = 最靠近文字）。贪心区间着色，共享柱子的线不同层。 */
    private val lanes: IntArray = assignLanes(this.links)
    val laneCount: Int = (lanes.maxOrNull() ?: -1) + 1

    companion object {
        val ALL_KINDS = setOf("合", "冲", "刑", "害", "克", "生")
    }

    /**
     * 本绘制层需要的留白高度（px）。行需要据此设置 padding，否则多层线会被裁切。
     * 结构：edgeGap + radius（最上层徽章） + (laneCount-1)*laneGap + drop（最下层下垂）
     */
    fun requiredPaddingPx(): Int = (edgeGap + radius + maxOf(0, laneCount - 1) * laneGap + drop).toInt()

    private fun assignLanes(items: List<GanZhiRelation.Link>): IntArray {
        if (items.isEmpty()) return IntArray(0)
        // 每个 lane 记录当前占用的最大列；新线只有当起点列 > 该值（完全不相交、不共享柱）才可复用
        val laneEnds = mutableListOf<Int>()
        val result = IntArray(items.size)
        val order = items.indices.sortedBy { minOf(items[it].from, items[it].to) }
        for (idx in order) {
            val a = minOf(items[idx].from, items[idx].to)
            val b = maxOf(items[idx].from, items[idx].to)
            var placed = false
            for (l in laneEnds.indices) {
                if (laneEnds[l] < a) {
                    laneEnds[l] = b
                    result[idx] = l
                    placed = true
                    break
                }
            }
            if (!placed) {
                laneEnds.add(b)
                result[idx] = laneEnds.size - 1
            }
        }
        return result
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    // 徽章底色：盖住穿过的连线，形成「空心圆」效果
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = if (dark) 0xFF2A2A2A.toInt() else Color.WHITE
    }
    // 徽章彩色描边
    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
    }
    // 半合：虚线圆环（实线=全合）；短划+圆点，笔锋柔和
    private val dashEffect = DashPathEffect(floatArrayOf(4f * density, 2.4f * density), 0f)
    // 徽章关系字（与描边同色）
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * density
        isFakeBoldText = true
    }
    private val path = Path()
    private val badgePath = Path()
    private val tmpRect = Rect()

    /**
     * 关系配色：取传统水墨淡彩，低饱和、与排盘纸墨风格相协。
     * 冲=青灰、克=赭红、合/半合=苔绿 —— 色相仍拉开，但整体含蓄不跳脱。
     */
    private fun colorOf(kind: GanZhiRelation.LinkKind): Int = when (kind) {
        GanZhiRelation.LinkKind.KE -> if (dark) 0xFFC99A92.toInt() else 0xFF9C5B4F.toInt()    // 赭红
        GanZhiRelation.LinkKind.CHONG -> if (dark) 0xFF9AA6AE.toInt() else 0xFF6E7C85.toInt() // 青灰
        GanZhiRelation.LinkKind.HAI -> if (dark) 0xFFA99BB2.toInt() else 0xFF7E6E8C.toInt()   // 灰紫
        GanZhiRelation.LinkKind.HE -> if (dark) 0xFF95B19C.toInt() else 0xFF5F8768.toInt()    // 苔绿
        GanZhiRelation.LinkKind.BANHE -> if (dark) 0xFFAEC1A4.toInt() else 0xFF7A9A72.toInt() // 浅苔绿
        GanZhiRelation.LinkKind.XING -> if (dark) 0xFFC2A0A8.toInt() else 0xFF9C6E7E.toInt()  // 绛灰
        GanZhiRelation.LinkKind.SHENG -> if (dark) 0xFF93A8BC.toInt() else 0xFF5E7994.toInt() // 黛蓝
    }

    override fun draw(canvas: Canvas) {
        if (columnCount <= 0 || links.isEmpty()) return
        val b = bounds
        val contentLeft = b.left + labelWidthPx.toFloat()
        val contentW = (b.right - contentLeft).coerceAtLeast(0f)
        if (contentW <= 0) return
        val colW = contentW / columnCount

        for ((idx, link) in links.withIndex()) {
            val c = colorOf(link.kind)
            linePaint.color = c
            val xi = contentLeft + (link.from + 0.5f) * colW
            val xj = contentLeft + (link.to + 0.5f) * colW
            val x1 = minOf(xi, xj)
            val x2 = maxOf(xi, xj)
            val midX = (x1 + x2) / 2f

            // 分层：lane 0 最靠近文字，lane 越大越靠外；两条重叠线因此错开高度
            val baseOffset = radius + edgeGap + (laneCount - 1 - lanes[idx]) * laneGap
            val lineY = if (above) b.top + baseOffset else b.bottom - baseOffset
            val endY = if (above) lineY + drop else lineY - drop

            // 门形折线：左端下垂 -> 水平 -> 右端下垂
            path.reset()
            path.moveTo(x1, endY)
            path.lineTo(x1, lineY)
            path.lineTo(x2, lineY)
            path.lineTo(x2, endY)
            canvas.drawPath(path, linePaint)

            // 「生」在水平线中点画方向箭头（from→to）
            if (link.kind == GanZhiRelation.LinkKind.SHENG) {
                val dir = if (link.from <= link.to) 1 else -1
                val a = 5f * density
                path.reset()
                path.moveTo(midX + dir * a, lineY - a * 0.7f)
                path.lineTo(midX + dir * a * 1.6f, lineY)
                path.lineTo(midX + dir * a, lineY + a * 0.7f)
                canvas.drawPath(path, linePaint)
            }

            // 空心圆徽章：铺底色盖住穿过的连线 -> 彩色描边 -> 彩色关系字
            canvas.drawCircle(midX, lineY, radius, badgeBgPaint)
            badgeStrokePaint.color = c
            // 半合用虚线圆环（drawPath 才能让 pathEffect 生效），其余实线
            val isBanhe = link.kind == GanZhiRelation.LinkKind.BANHE
            badgeStrokePaint.pathEffect = if (isBanhe) dashEffect else null
            badgePath.reset()
            badgePath.addCircle(midX, lineY, radius, Path.Direction.CW)
            canvas.drawPath(badgePath, badgeStrokePaint)
            val label = link.kind.label
            textPaint.color = c
            textPaint.getTextBounds(label, 0, label.length, tmpRect)
            val baseline = lineY - (tmpRect.top + tmpRect.bottom) / 2f
            canvas.drawText(label, midX, baseline, textPaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        linePaint.alpha = alpha
        badgeBgPaint.alpha = alpha
        badgeStrokePaint.alpha = alpha
        textPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        linePaint.colorFilter = colorFilter
        badgeBgPaint.colorFilter = colorFilter
        badgeStrokePaint.colorFilter = colorFilter
        textPaint.colorFilter = colorFilter
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
