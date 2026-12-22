package com.afterow.sanyaoyi.pageFrag

import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.BoardGestureHost
import com.afterow.sanyaoyi.DivinationActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.databinding.FragmentPage3Binding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.widgets.BoardMorphView
import com.afterow.sanyaoyi.widgets.NineYaoWheelView
import com.afterow.sanyaoyi.utils.BAGUA_TABLE
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import com.afterow.sanyaoyi.utils.NineYaoPoems

/**
 * 第三页：三才八阵九爻排盘。
 *
 * 三个经卦（上/中/下）相叠成九爻，自下而上正对洛书九数，
 * 按洛书方位排布显示顺逆、主爻化解，并展示对应卦的解卦诗。
 *
 * 交互（手势判定在 Activity 顶层，本页只提供命中与渲染）：
 *  - 抚盘：按住某一位出释义卡；
 *  - 换盘：双击盘面 / 双指捏合，方框九宫与圆形洛书盘互换，结果写回排盘配置。
 */
class Page3Fragment : Fragment(), BoardGestureHost {

    companion object {
        /**
         * 九爻每位的文字色。主爻/可化用强调色，普通位用主文字色（appText）而非次要文字色：
         * 次要文字色在夜间为 #98989D 灰，在深灰卦盘上对比度不足，阴爻断线尤其看不清。
         * 主文字色日间深、夜间白，跨主题都清晰；顺/逆仍由 ○/╳ 符号区分，不依赖颜色。
         */
        internal fun colorResFor(master: Boolean, resolved: Boolean): Int = when {
            master -> R.color.school_accent
            resolved -> R.color.app_accent
            else -> R.color.app_text
        }

        /** 九位各属三才：洛书 9/4/2 为上（天），3/5/7 为中（人），8/1/6 为下（地） */
        internal fun triaOf(number: Int): String = when (number) {
            9, 4, 2 -> "天"
            3, 5, 7 -> "人"
            else -> "地"
        }
    }

    private lateinit var binding: FragmentPage3Binding

    /** 本次排盘结果，抚盘释义与换盘都基于它重绘 */
    private var chart: NineYaoCalculator.Chart? = null

    /** 洛书数 → 方框盘格子 */
    private var cellViews: Map<Int, TextView> = emptyMap()

    /** 当前是否显示圆形洛书盘 */
    private var wheelShown = false

    /** 换盘形变的覆盖层，以及形变期间临时摘下的格子边框 */
    private var morphOverlay: BoardMorphView? = null
    private var morphDetached: List<Pair<TextView, Drawable?>> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentPage3Binding.inflate(inflater)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val intent = requireActivity().intent

        // 九爻卦序（先天序 1-8）：报数用归一后的报数，时间起卦用三才数
        val codes = intent.getStringExtra("jiuyaoCodes")
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 3 }
            ?: fallbackCodes(intent.getStringExtra("listData"))

        val chart = NineYaoCalculator.chart(codes)
        if (chart == null) {
            binding.jiuyaoTitle.text = "九爻排盘"
            binding.jiuyaoSubtitle.text = "暂无有效的三才卦序"
            binding.poemText.text = ""
            binding.poemReadings.text = ""
            return
        }
        this.chart = chart

        // 卦头：卦号 · 上中下三才卦名 · 门阵名
        binding.jiuyaoTitle.text = "${chart.code} · ${chart.upper.name}${chart.middle.name}${chart.lower.name}"
        binding.jiuyaoSubtitle.text = "${chart.upper.name}（上）· ${chart.middle.name}（中）· ${chart.lower.name}（下）　｜　${chart.arrayName}"

        // 九宫格：按洛书数把每位填到对应格子
        cellViews = mapOf(
            1 to binding.cell1, 2 to binding.cell2, 3 to binding.cell3,
            4 to binding.cell4, 5 to binding.cell5, 6 to binding.cell6,
            7 to binding.cell7, 8 to binding.cell8, 9 to binding.cell9
        )
        chart.positions.forEach { pos ->
            cellViews[pos.number]?.let { cell -> renderPosition(cell, pos) }
        }

        // 圆盘数据始终备好：换盘时只切可见性，不重排整页
        binding.jiuyaoWheel.cells = chart.positions.map { pos ->
            NineYaoWheelView.Cell(
                number = pos.number,
                name = pos.meaning,
                head = "${pos.image}${pos.number}",
                yang = pos.line == 1,
                symbol = wheelSymbol(pos),
                verdict = pos.resultText(),
                color = AppColors.c(colorResFor(pos.master, pos.resolved)),
                keBy = if (pos.favorable) pos.keText() else ""
            )
        }

        // 盘面形态：方框九宫 / 圆形洛书盘，二选一显示（双击或捏合盘面可直接切）
        applyBoardStyle(PaipanPrefs.jiuyaoWheel(requireContext()), animate = false)

        // 断语：由九爻顺逆状态实时推算，不查 JSON 静态 readings 表
        binding.poemReadings.text = chart.readings().joinToString("\n") { it.display() }

        // 解卦诗（诗文本身无算法，仍从原书数据读取）
        val poem = NineYaoPoems.poem(chart.code)
        if (poem != null && poem.lines.isNotEmpty()) {
            showPoem(chart, poem)
        } else {
            binding.poemTitle.text = "解卦诗"
            binding.poemText.text = "（该卦解卦诗暂缺）"
            // 诗句数据 185K，主线程不解析：这里先占位，后台解析完成后补全文案
            if (!NineYaoPoems.isLoaded()) {
                NineYaoPoems.onLoadedOnce { fillPoemLater(chart) }
            }
        }
    }

    override fun onDestroyView() {
        // 释义卡属于 Activity 的 content，视图销毁先收掉，避免指向已销毁的格子
        hidePeek()
        finishMorph()
        cellViews = emptyMap()
        super.onDestroyView()
    }

    // ------------------------------------------------------------ BoardGestureHost

    override fun boardRect(): FloatArray? {
        val grid = if (::binding.isInitialized) binding.jiuyaoGrid else null
        if (grid == null || grid.width == 0 || grid.height == 0) return null
        val loc = IntArray(2)
        grid.getLocationOnScreen(loc)
        return floatArrayOf(
            loc[0].toFloat(), loc[1].toFloat(),
            (loc[0] + grid.width).toFloat(), (loc[1] + grid.height).toFloat()
        )
    }

    override fun peekAtScreen(x: Float, y: Float): Boolean {
        if (!::binding.isInitialized) return false
        if (wheelShown) {
            val number = binding.jiuyaoWheel.cellNumberAt(x, y).takeIf { it > 0 } ?: return false
            val rect = binding.jiuyaoWheel.cellRectAt(x, y) ?: return false
            showPeek(number, rect)
            return true
        }
        val loc = IntArray(2)
        cellViews.forEach { (number, cell) ->
            if (cell.width == 0 || cell.height == 0) return@forEach
            cell.getLocationOnScreen(loc)
            if (x >= loc[0] && x <= loc[0] + cell.width &&
                y >= loc[1] && y <= loc[1] + cell.height
            ) {
                showPeek(
                    number,
                    RectF(
                        loc[0].toFloat(), loc[1].toFloat(),
                        (loc[0] + cell.width).toFloat(), (loc[1] + cell.height).toFloat()
                    )
                )
                return true
            }
        }
        return false
    }

    override fun hidePeek() {
        if (::binding.isInitialized) {
            cellViews.values.forEach { it.foreground = null }
            binding.jiuyaoWheel.pressedNumber = 0
        }
        (activity as? DivinationActivity)?.peekOverlay?.hide()
    }

    override fun toggleBoardStyle() {
        if (!isAdded) return
        hidePeek()
        val target = !wheelShown
        // 写回排盘配置：退出重进、切页回来都保持用户选定的形态
        PaipanPrefs.setJiuyaoWheel(requireContext(), target)
        applyBoardStyle(target, animate = true)
    }

    /**
     * 方框九宫 ↔ 圆形洛书盘。
     *
     * animate 为真时走 [BoardMorphView]：九位从当前格心飞到目标格心，字号同步收放，
     * 方框文字先淡出、圆盘爻象后半程淡入，圆环随进度画出；走完再切到真正的目标视图。
     * 盘面还没量出尺寸（首帧、页面不可见）或数据缺失时退回淡入，至少不会留空。
     */
    internal fun applyBoardStyle(wheel: Boolean, animate: Boolean) {
        if (!::binding.isInitialized) return
        wheelShown = wheel
        val target: View = if (wheel) binding.jiuyaoWheel else binding.jiuyaoBox
        val other: View = if (wheel) binding.jiuyaoBox else binding.jiuyaoWheel
        target.animate().cancel()
        other.animate().cancel()

        if (!animate || binding.jiuyaoGrid.width == 0 || chart == null) {
            finishMorph()
            if (animate) {
                fadeIn(target, other)
            } else {
                target.visibility = View.VISIBLE
                target.alpha = 1f
                other.visibility = View.GONE
                other.alpha = 1f
            }
            return
        }
        startMorph(wheel)
    }

    /** 兜底：盘面没量出尺寸时只做淡入，不做形变 */
    private fun fadeIn(target: View, other: View) {
        target.visibility = View.VISIBLE
        target.alpha = 0f
        target.animate().alpha(1f).setDuration(200).start()
        other.animate().alpha(0f).setDuration(120).withEndAction {
            other.visibility = View.GONE
            other.alpha = 1f
        }.start()
    }

    /**
     * 起形变：两个盘都留在布局里（外层 FrameLayout 按最高者撑开，动画中不会先塌后涨），
     * 自身隐掉，由覆盖层把九位画在中间位置。
     */
    private fun startMorph(wheel: Boolean) {
        finishMorph()
        val grid = binding.jiuyaoGrid
        val target: View = if (wheel) binding.jiuyaoWheel else binding.jiuyaoBox
        val other: View = if (wheel) binding.jiuyaoBox else binding.jiuyaoWheel
        target.visibility = View.VISIBLE
        target.alpha = 0f
        other.visibility = View.VISIBLE
        other.alpha = 0f

        // 目标盘刚由 GONE 转可见，圆盘是本轮才量的，等这一帧布局落定再取格心
        grid.post {
            if (!isAdded || !::binding.isInitialized) return@post
            val chart = chart ?: return@post
            if (grid.width == 0) return@post

            val overlay = BoardMorphView(requireContext())
            val wheelView = binding.jiuyaoWheel
            val gridLoc = IntArray(2)
            val wheelLoc = IntArray(2)
            grid.getLocationOnScreen(gridLoc)
            wheelView.getLocationOnScreen(wheelLoc)
            val dx = (wheelLoc[0] - gridLoc[0]).toFloat()
            val dy = (wheelLoc[1] - gridLoc[1]).toFloat()

            val center = PointF()
            wheelView.wheelCenter(center)
            overlay.circleX = center.x + dx
            overlay.circleY = center.y + dy
            overlay.circleR = wheelView.wheelRadius()
            // 目标盘是方框时，爻象从圆盘飞回方框，文字的进出次序也要跟着反过来
            overlay.boxIncoming = !wheel
            // 下半列表跟着圆盘一起进场（方框盘没有这一列，往方框换时它先退）
            overlay.listSource = wheelView

            val radius = wheelView.wheelRadius()
            val cellLoc = IntArray(2)
            val detached = ArrayList<Pair<TextView, Drawable?>>(9)
            overlay.cells = chart.positions.mapNotNull { pos ->
                val cellView = cellViews[pos.number] ?: return@mapNotNull null
                val slot = NineYaoWheelView.SPOT[pos.number] ?: return@mapNotNull null
                val targetCell = wheelView.cells.firstOrNull { it.number == pos.number }
                    ?: return@mapNotNull null
                // 覆盖层与盘面容器同原点，格子中心直接换算成容器坐标
                cellView.getLocationOnScreen(cellLoc)
                val fromBox = PointF(
                    (cellLoc[0] - gridLoc[0] + cellView.width / 2f),
                    (cellLoc[1] - gridLoc[1] + cellView.height / 2f)
                )
                val wheelSlot = PointF()
                wheelView.slotCenter(pos.number, wheelSlot)
                // 飞行的两端：当前样式的格心 → 目标样式的格心
                val fromX = if (wheel) fromBox.x else wheelSlot.x + dx
                val fromY = if (wheel) fromBox.y else wheelSlot.y + dy
                val toX = if (wheel) wheelSlot.x + dx else fromBox.x
                val toY = if (wheel) wheelSlot.y + dy else fromBox.y
                // 方框格的边框不跟着飞，否则一格方框会掠过圆盘，只剩文字移动
                detached += cellView to cellView.background
                cellView.background = null
                BoardMorphView.Cell(
                    view = cellView,
                    fromX = fromX, fromY = fromY,
                    toX = toX, toY = toY,
                    radius = radius,
                    slotScale = slot.scale,
                    flip = slot.flip,
                    target = targetCell
                )
            }
            morphDetached = detached
            morphOverlay = overlay
            overlay.onFinished = { endMorph() }
            grid.addView(
                overlay,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            val frozen = freezeMorphAt
            if (frozen != null) {
                overlay.frozenProgress = frozen
                overlay.invalidate()
            } else {
                overlay.play()
            }
        }
    }

    /** 形变走完：撤掉覆盖层，把格子边框还给方框，切到目标盘 */
    private fun endMorph() {
        morphOverlay?.let { overlay ->
            overlay.cancel()
            (overlay.parent as? ViewGroup)?.removeView(overlay)
        }
        morphOverlay = null
        morphDetached.forEach { (cell, background) -> cell.background = background }
        morphDetached = emptyList()
        if (!::binding.isInitialized) return
        val target: View = if (wheelShown) binding.jiuyaoWheel else binding.jiuyaoBox
        val other: View = if (wheelShown) binding.jiuyaoBox else binding.jiuyaoWheel
        target.alpha = 1f
        target.visibility = View.VISIBLE
        other.alpha = 1f
        other.visibility = View.GONE
    }

    /** 截图用：不为空时形变固定在指定进度、不跑动画，方便取中途帧 */
    internal var freezeMorphAt: Float? = null

    /** 形变覆盖层（截图与测试用），没有形变时为空 */
    internal val currentMorph: BoardMorphView? get() = morphOverlay

    /** 立即收掉形变（切页、重进、或再次换盘）：直接落到当前样式的终态 */
    private fun finishMorph() {
        if (morphOverlay == null && morphDetached.isEmpty()) return
        endMorph()
    }

    // ------------------------------------------------------------ 抚盘释义

    /** 屏幕坐标 → 洛书数（1..9），未命中返回 null */
    internal fun cellNumberAtScreen(x: Float, y: Float): Int? {
        if (!::binding.isInitialized) return null
        if (wheelShown) {
            return binding.jiuyaoWheel.cellNumberAt(x, y).takeIf { it > 0 }
        }
        val loc = IntArray(2)
        cellViews.forEach { (number, cell) ->
            if (cell.width == 0 || cell.height == 0) return@forEach
            cell.getLocationOnScreen(loc)
            if (x >= loc[0] && x <= loc[0] + cell.width &&
                y >= loc[1] && y <= loc[1] + cell.height
            ) return number
        }
        return null
    }

    /**
     * 弹某一位的释义：位名·九义作标题，下列三才、阴阳爻与爻位、判词、克制关系。
     * 内容全部取自 [NineYaoCalculator.Position]，与盘面、断语同源，不另建一份文案。
     */
    internal fun showPeek(number: Int, cellRect: RectF) {
        val pos = chart?.positions?.firstOrNull { it.number == number } ?: return
        val accent = AppColors.c(colorResFor(pos.master, pos.resolved))

        // 格位高亮：方框描一层淡绿，圆盘在命中格心画一层淡底
        if (wheelShown) {
            binding.jiuyaoWheel.pressedNumber = number
        } else {
            cellViews[number]?.let { cell -> cell.foreground = pressHighlight() }
        }

        val rows = buildList {
            add("三才" to "${triaOf(number)}位 · ${if (pos.yangPosition) "阳位" else "阴位"}")
            add(
                "爻象" to buildString {
                    append(if (pos.line == 1) "阳爻" else "阴爻")
                    if (pos.master) append(if (pos.line == 1) " · 主动" else " · 主静")
                }
            )
            add("判词" to pos.resultText())
            add(
                "克" to when {
                    pos.master -> "主爻不受克"
                    pos.favorable && pos.keBy.isNotEmpty() -> "${pos.keText()}克"
                    pos.resolved -> "被主爻化解"
                    else -> "无相克"
                }
            )
        }
        val overlay = (activity as? DivinationActivity)?.peekOverlay ?: return
        overlay.show(cellRect, accent, "${pos.image}${classicNumeral(pos.number)} · ${pos.meaning}", rows)
    }

    /**
     * 按压高亮：统一用主题强调色描边 + 极淡填充。
     * 不跟着格内文字色走——顺爻是黑字，用它描边会变成一坨灰，看不出「正在按住」。
     */
    private fun pressHighlight(): GradientDrawable = GradientDrawable().apply {
        val accent = AppColors.c(R.color.app_accent)
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 8f * resources.displayMetrics.density
        setColor((accent and 0x00FFFFFF) or 0x1A000000)
        setStroke((1.5f * resources.displayMetrics.density).toInt(), accent)
    }

    // ------------------------------------------------------------ 渲染

    /** 诗句在后台解析完成后回调：只补解卦诗那一段，不重排整页 */
    private fun fillPoemLater(chart: NineYaoCalculator.Chart) {
        if (!isAdded || view == null) return
        val poem = NineYaoPoems.poem(chart.code) ?: return
        if (poem.lines.isEmpty()) return
        showPoem(chart, poem)
    }

    /** 解卦诗标题与正文的唯一渲染入口，首帧与异步补全共用 */
    private fun showPoem(chart: NineYaoCalculator.Chart, poem: NineYaoPoems.Poem) {
        binding.poemTitle.text =
            "解卦诗 · ${chart.code} ${chart.upper.name}${chart.middle.name}${chart.lower.name}"
        binding.poemText.text = poem.poemText()
    }

    /** 方框盘用文字符号，圆盘用几何图形，两边取同一套语义 */
    private fun wheelSymbol(pos: NineYaoCalculator.Position): NineYaoWheelView.Symbol = when {
        pos.master -> if (pos.line == 1) NineYaoWheelView.Symbol.DONG else NineYaoWheelView.Symbol.JING
        pos.resolved -> NineYaoWheelView.Symbol.HUA
        pos.favorable -> NineYaoWheelView.Symbol.SHUN
        else -> NineYaoWheelView.Symbol.NI
    }

    /** 渲染单个爻位：位名、爻象、书中同款符号（顺○/逆╳/可化⊕/主爻动静），主爻/可化着色 */
    private fun renderPosition(cell: TextView, pos: NineYaoCalculator.Position) {
        val text = buildString {
            append("${pos.image}${pos.number}\n")
            append("${pos.lineText()}\n")
            append(pos.symbolText())
        }
        cell.text = text
        cell.setTextColor(AppColors.c(colorResFor(pos.master, pos.resolved)))
        // 格子里的爻线、○╳⊕ 对读屏念不出意义，补一条完整描述
        cell.contentDescription = buildString {
            append("${pos.image}${classicNumeral(pos.number)}")
            append(if (pos.line == 1) "阳爻" else "阴爻")
            append(pos.resultText())
            if (pos.favorable && pos.keBy.isNotEmpty()) append("，${pos.keText()}克")
        }
    }

    /** 洛书数写成汉字，与位名一致（天九而非天9） */
    private fun classicNumeral(n: Int): String = "一二三四五六七八九".getOrNull(n - 1)?.toString() ?: "$n"

    /**
     * 缺少九爻卦序时的兜底：三爻阴阳只能定出一个经卦，无法唯一确定上/中/下三才卦。
     * 旧实现把「阳→乾1、阴→坤8」，导致卦号只会在 {1,8}³ 的 8 种极端组合里打转。
     * 这里改为把三爻合成的单一经卦作为下卦，中/上卦按先天序依次循环，
     * 使兜底也能覆盖到 1-8 的各类卦序（正常起卦路径均已显式传入 jiuyaoCodes）。
     */
    private fun fallbackCodes(listString: String?): List<Int> {
        val lines = listString?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (lines == null || lines.size != 3) return listOf(1, 2, 3)
        val lower = BAGUA_TABLE.indexOfFirst { it.lines == lines }.let { if (it >= 0) it + 1 else 1 }
        return listOf(lower % 8 + 1, (lower + 1) % 8 + 1, lower)
    }
}
