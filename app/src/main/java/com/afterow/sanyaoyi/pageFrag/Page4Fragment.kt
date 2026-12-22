package com.afterow.sanyaoyi.pageFrag

import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.DivinationActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.GuaInfo
import com.afterow.sanyaoyi.utils.XiaoChengTuCalculator
import com.afterow.sanyaoyi.widgets.ChaseOverlayView
import com.afterow.sanyaoyi.widgets.XiaoChengWheelView
import java.time.LocalDateTime
import kotlin.math.hypot

/**
 * 第四页：小成图排盘（传统小成图排盘体系）。
 *
 * 天地数 → 九宫装盘（本卦/之卦/互卦/中宫归藏）→ 阖辟往来四象判吉凶。
 * 卦序由起卦方式决定：
 *   1) 显式传入 xiaochengCodes（四天地数）；
 *   2) jiuyaoCodes（三先天数）按三数转天地数展开；
 *   3) 排盘时间按文档三才数时间起法（LunarUtils 三才数 → 先天序 → 天地数）；
 *   4) 当前时间兜底。
 * 底部标注本次所用的起卦方式。
 *
 * 盘面两种读法（方框九宫与圆形洛书盘都支持，数据同源）：
 *  - 点一宫「追卦」：天盘卦在後天八卦里另有本宫，点上一条弧把这段路画出来，可接着往下追；
 *  - 按住一宫「抚盘」：释义卡摊开这一宫的升降、得配与阖辟往来判词，抬手即散。
 */
class Page4Fragment : Fragment() {

    private lateinit var root: View
    private val cells = mutableMapOf<Int, TextView>()

    private var chart: XiaoChengTuCalculator.Chart? = null
    private var wheelShown = false
    private var wheel: XiaoChengWheelView? = null

    /** 追卦链：宫数按点击顺序；末尾是刚追到的那一宫 */
    private val chain = mutableListOf<Int>()
    private var chase: ChaseOverlayView? = null
    private var chainLine: TextView? = null

    /** 归藏动画：七步「两卦归藏」序列，按 [STEP_MS] 自动推进 */
    private var guiCangPanel: TextView? = null
    private var guiCangSteps: List<GuiCangStep> = emptyList()
    private var guiCangIndex = -1
    private val guiCangHandler = Handler(Looper.getMainLooper())

    /** 抚盘：按住所在宫，满 [PEEK_HOLD_MS] 弹出释义 */
    private var pressedNumber = 0
    private var peekShowing = false
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var moved = false
    private val peekHandler = Handler(Looper.getMainLooper())
    private val peekTask = Runnable { showPeek(pressedNumber) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        root = inflater.inflate(R.layout.fragment_page4, container, false)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        cells.apply {
            put(1, root.findViewById(R.id.xct1)); put(2, root.findViewById(R.id.xct2))
            put(3, root.findViewById(R.id.xct3)); put(4, root.findViewById(R.id.xct4))
            put(5, root.findViewById(R.id.xct5)); put(6, root.findViewById(R.id.xct6))
            put(7, root.findViewById(R.id.xct7)); put(8, root.findViewById(R.id.xct8))
            put(9, root.findViewById(R.id.xct9))
        }
        chainLine = root.findViewById(R.id.xctChain)

        val numbers = initialNumbers()

        // 盘面形态：方框九宫 / 圆形洛书盘，二选一显示（样式在排盘配置里切换）
        wheelShown = PaipanPrefs.xiaochengWheel(requireContext())
        wheel = root.findViewById(R.id.xctWheel)
        root.findViewById<View>(R.id.xctBox).visibility = if (wheelShown) View.GONE else View.VISIBLE
        wheel?.visibility = if (wheelShown) View.VISIBLE else View.GONE

        render(numbers)
        renderSource()
        renderRelationRules()
        installChaseLayer()
        bindGestures()
        bindGuiCang()
    }

    override fun onDestroyView() {
        // 释义卡挂在 Activity 的 content 上，视图销毁前先收掉，避免指向已销毁的格子
        peekHandler.removeCallbacks(peekTask)
        guiCangHandler.removeCallbacksAndMessages(null)
        hidePeek()
        chase = null
        chainLine = null
        guiCangPanel = null
        wheel = null
        chain.clear()
        cells.clear()
        super.onDestroyView()
    }

    // ------------------------------------------------------------ 追卦与抚盘

    /** 连线层盖在盘上：与方框/圆盘同一矩形，只画线，不接事件 */
    private fun installChaseLayer() {
        val grid = root.findViewById<FrameLayout>(R.id.xctGrid) ?: return
        val layer = ChaseOverlayView(requireContext())
        grid.addView(
            layer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        chase = layer
    }

    /**
     * 挂手势：方框逐格挂，圆盘整块挂（按落点反查宫数）。
     *
     * 监听器一律返回 false，把事件让回给父级——小成图在 ScrollView 里，
     * 上下滑动、中宫下滑唤记录都要能照常走。
     */
    private fun bindGestures() {
        cells.forEach { (number, cell) ->
            cell.isClickable = true
            cell.setOnTouchListener { _, event -> onCellTouch(event) { number } }
        }
        wheel?.let { view ->
            view.isClickable = true
            view.setOnTouchListener { _, event ->
                onCellTouch(event) { view.cellNumberAt(event.rawX, event.rawY) }
            }
        }
    }

    private fun onCellTouch(event: MotionEvent, numberAt: () -> Int): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopGuiCang()
                val number = numberAt()
                if (number <= 0) return false
                pressedNumber = number
                moved = false
                peekShowing = false
                downX = event.rawX
                downY = event.rawY
                downAt = SystemClock.uptimeMillis()
                peekHandler.removeCallbacks(peekTask)
                peekHandler.postDelayed(peekTask, PEEK_HOLD_MS)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!moved && hypot(event.rawX - downX, event.rawY - downY) >
                    MOVE_SLOP_DP * resources.displayMetrics.density
                ) {
                    moved = true
                    peekHandler.removeCallbacks(peekTask)
                    if (peekShowing) hidePeek()
                }
            }

            MotionEvent.ACTION_UP -> {
                peekHandler.removeCallbacks(peekTask)
                val held = SystemClock.uptimeMillis() - downAt
                when {
                    peekShowing -> hidePeek()
                    !moved && held <= TAP_MS -> chase(pressedNumber)
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                peekHandler.removeCallbacks(peekTask)
                hidePeek()
            }
        }
        return false
    }

    /**
     * 追一步：从这一宫引到它天盘卦的本宫。
     *
     * 「本宫」＝天盘卦在後天八卦（地盘）里自己占的那一宫，所以「卦归本宫」这件事
     * 在盘上是能走出来的；走到自己那一宫即到头（坤归坤宫之类）。
     */
    internal fun chase(number: Int) {
        val c = chart ?: return
        if (number <= 0 || c.palaces.none { it.number == number }) return
        stopGuiCang()
        hidePeek()

        if (chain.lastOrNull() != number) {
            chain.clear()
            chain.add(number)
        }
        val target = benGongOf(number)
        if (target != null && target != number) {
            // 链太长会绕成一团，超过四步就从这一步重开
            if (chain.size >= MAX_CHAIN) {
                chain.clear()
                chain.add(number)
            }
            chain.add(target)
        }
        drawChain(reachedEnd = target == null || target == number)
    }

    /** 天盘卦的本宫宫数；中宫无地盘，按归藏上卦走 */
    private fun benGongOf(number: Int): Int? {
        val c = chart ?: return null
        val palace = c.palaces.firstOrNull { it.number == number } ?: return null
        return c.palaces.firstOrNull { it.diPan == palace.tianPan.name }?.number
    }

    private fun drawChain(reachedEnd: Boolean) {
        val layer = chase
        val grid = root.findViewById<FrameLayout>(R.id.xctGrid)
        if (layer != null && grid != null) {
            layer.show(chain.toList(), chainRects(grid))
        }
        chainLine?.apply {
            if (chain.isEmpty()) {
                visibility = View.GONE
            } else {
                visibility = View.VISIBLE
                text = buildChainText(reachedEnd)
            }
        }
    }

    /** 把每个宫的矩形换到连线层的坐标系（连线层与 xctGrid 同尺寸、同原点） */
    private fun chainRects(grid: FrameLayout): Map<Int, RectF> {
        val out = mutableMapOf<Int, RectF>()
        if (wheelShown) {
            val view = wheel ?: return out
            val gridLoc = IntArray(2)
            grid.getLocationOnScreen(gridLoc)
            chain.forEach { number ->
                view.cellRectFor(number)?.let { r ->
                    out[number] = RectF(
                        r.left - gridLoc[0], r.top - gridLoc[1],
                        r.right - gridLoc[0], r.bottom - gridLoc[1]
                    )
                }
            }
        } else {
            cells.forEach { (number, cell) ->
                if (cell.width == 0 || cell.height == 0) return@forEach
                // offsetDescendantRectToMyCoords 是把传入矩形「按位移叠加」，不是重算，
                // 所以每次都从该格自己的局部矩形起算，否则坐标会一路累加
                val r = Rect(0, 0, cell.width, cell.height)
                grid.offsetDescendantRectToMyCoords(cell, r)
                out[number] = RectF(r)
            }
        }
        return out
    }

    private fun buildChainText(reachedEnd: Boolean): String {
        val c = chart ?: return ""
        val parts = chain.mapNotNull { number ->
            val palace = c.palaces.firstOrNull { it.number == number } ?: return@mapNotNull null
            "${palace.position}${palace.number}·${palace.tianPan.name}"
        }
        if (parts.isEmpty()) return ""
        val tail = if (reachedEnd) "（本宫即本位，到此为止）" else ""
        return "追卦　" + parts.joinToString(" → ") + tail
    }

    /**
     * 抚盘释义：升降、得配、阖辟往来与吉凶一并摊开，也对齐「为什么这样判」。
     * 内容与 [XiaoChengTuCalculator.relation] 同源，不另建一份判词。
     */
    internal fun showPeek(number: Int) {
        val c = chart ?: return
        val palace = c.palaces.firstOrNull { it.number == number } ?: return
        val overlay = (activity as? DivinationActivity)?.peekOverlay ?: return
        val rect = peekAnchor(number) ?: return

        peekShowing = true
        if (!wheelShown) cells[number]?.foreground = pressHighlight()

        if (palace.number == 5) {
            val upper = c.centerUpper.name
            val lower = c.centerLower.name
            val name = palace.hexName ?: "—"
            val rows = listOf(
                "重卦" to "$name（$upper 上 · $lower 下）",
                "上卦" to "$upper · 四正归藏所得",
                "下卦" to "$lower · 四隅归藏所得",
                "口诀" to "两卦三爻相对：同者阴，异者阳"
            )
            overlay.show(rect, AppColors.c(R.color.c_8d6e2f), "中宫 5 · 归藏$name", rows)
            return
        }

        val relation = palace.relation ?: return
        val diPan = palace.diPan ?: return
        val tian = palace.tianPan.name
        val why = buildString {
            append("上").append(if (XiaoChengTuCalculator.isRisingGua(tian)) "升" else "降")
            append("下").append(if (XiaoChengTuCalculator.isRisingGua(diPan)) "升" else "降")
            append(" 为").append(relation.xiang)
            append("；")
            append(if (relation.match == "得配") "一阴一阳，得配" else "同阴同阳，失配")
        }
        val rows = listOf(
            "天盘" to "$tian（${side(tian)}）",
            "地盘" to "$diPan（${side(diPan)}）",
            "来源" to palace.source,
            "判词" to "${relation.xiang}·${relation.pattern}·阴阳${relation.match} → ${relation.result}",
            "依据" to why
        )
        overlay.show(
            rect,
            AppColors.c(resultColor(relation.result)),
            "${palace.position}${palace.number} · ${tian}临$diPan",
            rows
        )
    }

    private fun side(name: String): String =
        (if (XiaoChengTuCalculator.isYangGua(name)) "阳卦" else "阴卦") +
            "·" + (if (XiaoChengTuCalculator.isRisingGua(name)) "升" else "降")

    internal fun hidePeek() {
        peekShowing = false
        cells.values.forEach { it.foreground = null }
        (activity as? DivinationActivity)?.peekOverlay?.hide()
    }

    /** 释义卡定位用：取这一格在屏幕上的矩形 */
    private fun peekAnchor(number: Int): RectF? {
        if (wheelShown) return wheel?.cellRectFor(number)
        val cell = cells[number] ?: return null
        if (cell.width == 0 || cell.height == 0) return null
        val loc = IntArray(2)
        cell.getLocationOnScreen(loc)
        return RectF(
            loc[0].toFloat(), loc[1].toFloat(),
            (loc[0] + cell.width).toFloat(), (loc[1] + cell.height).toFloat()
        )
    }

    /** 按压高亮：主题强调色描边 + 极淡填充，与九爻页同一套观感 */
    private fun pressHighlight(): GradientDrawable = GradientDrawable().apply {
        val accent = AppColors.c(R.color.app_accent)
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 8f * resources.displayMetrics.density
        setColor((accent and 0x00FFFFFF) or 0x1A000000)
        setStroke((1.5f * resources.displayMetrics.density).toInt(), accent)
    }

    // ------------------------------------------------------------ 归藏动画

    /**
     * 中宫归藏的过程，在盘上分七步走：
     *   四正两两归藏 → 上卦；四隅两两归藏 → 下卦；上下相重 → 中宫重卦。
     * 每步点亮参与的宫位，并把逐爻「同者阴、异者阳」摊开，省得读者自己在心里异或。
     */
    private fun bindGuiCang() {
        guiCangPanel = root.findViewById(R.id.xctGuiCangStep)
        root.findViewById<View>(R.id.xctGuiCangPlay)?.setOnClickListener { playGuiCang() }
    }

    /** 归藏的一步：谁与谁归藏、得什么卦、逐爻怎么来、点亮哪几宫 */
    internal data class GuiCangStep(
        val title: String,
        val equation: String,
        val detail: String,
        val cells: List<Int>
    )

    internal fun playGuiCang() {
        if (chart == null) return
        freezeGuiCangAt(0)
        noteGuiCangStep(0)
    }

    /** 把每一步的卦算出来（与 [XiaoChengTuCalculator.chart] 同源，不另立一份推导） */
    internal fun buildGuiCangSteps(c: XiaoChengTuCalculator.Chart): List<GuiCangStep> {
        fun p(number: Int): GuaInfo? = c.palace(number)?.tianPan
        val benUpper = p(9) ?: return emptyList()
        val benLower = p(1) ?: return emptyList()
        val zhiUpper = p(3) ?: return emptyList()
        val zhiLower = p(7) ?: return emptyList()
        val benHuUpper = p(4) ?: return emptyList()
        val benHuLower = p(2) ?: return emptyList()
        val zhiHuUpper = p(8) ?: return emptyList()
        val zhiHuLower = p(6) ?: return emptyList()

        val side1 = XiaoChengTuCalculator.guiCang(benUpper, benLower)
        val side2 = XiaoChengTuCalculator.guiCang(zhiUpper, zhiLower)
        val upper = XiaoChengTuCalculator.guiCang(side1, side2)
        val corner1 = XiaoChengTuCalculator.guiCang(benHuUpper, benHuLower)
        val corner2 = XiaoChengTuCalculator.guiCang(zhiHuUpper, zhiHuLower)
        val lower = XiaoChengTuCalculator.guiCang(corner1, corner2)

        return listOf(
            GuiCangStep(
                "四正 · 本卦上下",
                "本上 ${benUpper.name} ⊕ 本下 ${benLower.name} = ${side1.name}",
                lineDetail(benUpper, benLower, side1), listOf(9, 1)
            ),
            GuiCangStep(
                "四正 · 之卦上下",
                "之上 ${zhiUpper.name} ⊕ 之下 ${zhiLower.name} = ${side2.name}",
                lineDetail(zhiUpper, zhiLower, side2), listOf(3, 7)
            ),
            GuiCangStep(
                "四正 · 归出上卦",
                "${side1.name} ⊕ ${side2.name} = ${upper.name}",
                lineDetail(side1, side2, upper), listOf(9, 1, 3, 7)
            ),
            GuiCangStep(
                "四隅 · 本互上下",
                "本互上 ${benHuUpper.name} ⊕ 本互下 ${benHuLower.name} = ${corner1.name}",
                lineDetail(benHuUpper, benHuLower, corner1), listOf(4, 2)
            ),
            GuiCangStep(
                "四隅 · 之互上下",
                "之互上 ${zhiHuUpper.name} ⊕ 之互下 ${zhiHuLower.name} = ${corner2.name}",
                lineDetail(zhiHuUpper, zhiHuLower, corner2), listOf(8, 6)
            ),
            GuiCangStep(
                "四隅 · 归出下卦",
                "${corner1.name} ⊕ ${corner2.name} = ${lower.name}",
                lineDetail(corner1, corner2, lower), listOf(4, 2, 8, 6)
            ),
            GuiCangStep(
                "两卦相重",
                "${lower.name}（下）+ ${upper.name}（上）= ${c.centerHexName}",
                "六爻：下三爻取${lower.name}，上三爻取${upper.name}，初爻至上爻连成重卦",
                listOf(5)
            )
        )
    }

    /** 逐爻摊开：初/二/三爻各是几异几同，最后一句口诀 */
    private fun lineDetail(a: GuaInfo, b: GuaInfo, result: GuaInfo): String {
        val labels = listOf("初", "二", "三")
        val parts = a.lines.indices.map { i ->
            val x = a.lines[i]
            val y = b.lines[i]
            "${labels[i]} ${x}⊕${y}=${result.lines[i]}${if (x == y) "同" else "异"}"
        }
        return parts.joinToString("　") + "\n同者阴 · 异者阳"
    }

    /** 测试钩子：把动画定格在第 [index] 步，不排后续帧 */
    internal fun freezeGuiCangAt(index: Int) {
        val c = chart ?: return
        guiCangHandler.removeCallbacksAndMessages(null)
        guiCangSteps = buildGuiCangSteps(c)
        showGuiCangStep(index)
    }

    internal fun showGuiCangStep(index: Int) {
        val step = guiCangSteps.getOrNull(index) ?: return
        guiCangIndex = index
        highlightGuiCang(step.cells)
        guiCangPanel?.apply {
            visibility = View.VISIBLE
            text = "归藏 ${index + 1}/${guiCangSteps.size} · ${step.title}\n" +
                "${step.equation}\n${step.detail}"
            contentDescription = "归藏第${index + 1}步，${step.equation}"
        }
    }

    private fun noteGuiCangStep(index: Int) {
        guiCangHandler.removeCallbacksAndMessages(null)
        if (index >= guiCangSteps.lastIndex) {
            guiCangHandler.postDelayed({ stopGuiCang() }, FINAL_HOLD_MS)
            return
        }
        guiCangHandler.postDelayed({
            showGuiCangStep(index + 1)
            noteGuiCangStep(index + 1)
        }, STEP_MS)
    }

    /** 收掉动画：清高亮、收起过程卡，恢复正常盘面 */
    internal fun stopGuiCang() {
        guiCangHandler.removeCallbacksAndMessages(null)
        guiCangIndex = -1
        highlightGuiCang(emptyList())
        guiCangPanel?.apply {
            visibility = View.GONE
            text = ""
        }
    }

    /** 点亮参与的宫位：方框盘描边、圆盘画圈 */
    private fun highlightGuiCang(numbers: Collection<Int>) {
        val set = numbers.toSet()
        cells.forEach { (number, cell) ->
            cell.foreground = if (number in set) pressHighlight() else null
        }
        wheel?.highlight = set
    }

    // ------------------------------------------------------------ 排盘

    /** 底部阖辟往来判定规则：与 [XiaoChengTuCalculator.relation] 完全同源 */
    private fun renderRelationRules() {
        root.findViewById<TextView>(R.id.xctRelationText).text = buildString {
            appendLine("升降　升：乾·震·艮·离　降：坎·坤·巽·兑")
            appendLine("　　　阳升唯坎降，阴降唯离升")
            appendLine("四象　上降下升→阖(向心)　上升下降→辟(离心)")
            appendLine("　　　双升→往(外引)　双降→来(内引)")
            appendLine("得配　阳卦乾震坎艮·阴卦坤巽离兑")
            appendLine("　　　一阴一阳为得配　同阴同阳为失配")
            append("吉凶　阖：得吉/失凶　辟：得害/失利\n")
            append("　　　往：得亨/失悔　来：得贞/失吝")
        }
    }

    /** 依据 Intent 与排盘时间推导四个天地数 */
    private fun initialNumbers(): List<Int> {
        val intent = requireActivity().intent

        // 1) 显式传入的小成图四数
        intent.getStringExtra("xiaochengCodes")
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 4 }
            ?.let { return it }

        // 2) 九爻三才卦序（先天序 1-8）→ 三数转天地数
        intent.getStringExtra("jiuyaoCodes")
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 3 }
            ?.let { XiaoChengTuCalculator.fromXianTian3(it)?.let { nums -> return nums } }

        // 3) 排盘时间 → 文档三才数时间起法
        val dateTime = intent.getStringExtra("dateTime")
            ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?: LocalDateTime.now()
        return XiaoChengTuCalculator.fromDateTimeDoc(
            dateTime.year, dateTime.monthValue, dateTime.dayOfMonth,
            dateTime.hour, dateTime.minute, dateTime.second
        )
    }

    /** 底部标注本次起卦方式 */
    private fun renderSource() {
        val intent = requireActivity().intent
        val source = intent.getStringExtra("source") ?: RecordSource.TIME
        val label = when (source) {
            RecordSource.TIME -> "时间起卦 · 文档三才数起法"
            RecordSource.RANDOM -> "随机起卦"
            RecordSource.COUNTING -> "报数起卦"
            RecordSource.MANUAL -> "指定起卦"
            RecordSource.RECORD -> "历史卦例"
            else -> "卦例"
        }
        root.findViewById<TextView>(R.id.xctSourceText).text = "起卦方式：$label"
    }

    /** 渲染整张小成图盘 */
    private fun render(numbers: List<Int>) {
        val chart = XiaoChengTuCalculator.chart(numbers) ?: run {
            root.findViewById<TextView>(R.id.xctTitle).text = "小成图排盘"
            root.findViewById<TextView>(R.id.xctSubtitle).text = "暂无有效的卦序"
            return
        }
        this.chart = chart

        root.findViewById<TextView>(R.id.xctTitle).text = "${chart.benName} 之 ${chart.zhiName}"
        root.findViewById<TextView>(R.id.xctSubtitle).text =
            "本卦 ${chart.benName}　→　之卦 ${chart.zhiName}　｜　${chart.numbers.joinToString("")}"

        chart.palaces.forEach { palace ->
            cells[palace.number]?.let { cell -> renderPalace(cell, palace) }
        }
        renderWheel(chart)

        // 中宫归藏：精简为四正/四隅归藏所得上下卦与重卦，附归藏口诀
        root.findViewById<TextView>(R.id.xctGuiCangText).text = buildString {
            append("中宫 ${chart.centerHexName}　上${chart.centerUpper.name}·下${chart.centerLower.name}\n")
            append("四正归藏得上卦 ${chart.centerUpper.name}　四隅归藏得下卦 ${chart.centerLower.name}\n")
            append("归藏口诀：两卦三爻相对，同者阴、异者阳")
        }
    }

    /** 圆形洛书盘：同一份九宫数据，按洛书区位画成圆图 */
    private fun renderWheel(chart: XiaoChengTuCalculator.Chart) {
        val view = wheel ?: return
        view.cells = chart.palaces.map { palace ->
            val isCenter = palace.hexName != null
            XiaoChengWheelView.Cell(
                number = palace.number,
                head = if (isCenter) "中宫" else "${palace.position}${palace.number}",
                name = palace.hexName ?: palace.tianPan.name,
                lines = palace.linesTopFirst().map { it == 1 },
                foot = if (isCenter) {
                    "归藏"
                } else {
                    buildString {
                        append(palace.source)
                        palace.relation?.result?.let { append("·$it") }
                    }
                },
                color = AppColors.c(
                    if (isCenter) R.color.app_text else resultColor(palace.relation?.result)
                )
            )
        }
    }

    /**
     * 渲染单个宫位：突出卦名与爻象，来源/阖辟/吉凶压成一行小字。
     * 中宫显示六爻重卦名与六爻，其余宫显示天盘卦名与三爻。
     */
    private fun renderPalace(cell: TextView, palace: XiaoChengTuCalculator.Palace) {
        val isCenter = palace.hexName != null
        val head = "${palace.position}${palace.number}"
        val relation = palace.relation
        val result = relation?.result

        val body = if (isCenter) {
            // 中宫：重卦名 + 归藏标注，六爻与上下卦在中宫说明卡片展示，避免格内溢出
            "$head\n${palace.hexName}\n归藏重卦\n中宫"
        } else {
            // 其余宫：卦名 + 竖排三爻 + 来源·阖辟·吉凶
            // linesTopFirst 把「下→上」的存储序翻成屏幕序，否则兑会画成巽、震会画成艮
            val yao = palace.linesTopFirst().joinToString("\n") { if (it == 1) "━━━" else "━ ━" }
            val foot = buildString {
                append(palace.source)
                if (relation != null) append("·").append(relation.xiang)
                if (result != null) append("·").append(result)
            }
            "$head\n${palace.tianPan.name}\n$yao\n$foot"
        }

        cell.text = body
        cell.setTextColor(AppColors.c(resultColor(result)))
        cell.contentDescription = if (isCenter) {
            "中宫$head 归藏重卦${palace.hexName}，点按追卦，按住看释义"
        } else {
            "$head，天盘${palace.tianPan.name}，地盘${palace.diPan}，" +
                "${relation?.xiang}${result}，点按追卦，按住看释义"
        }
    }

    /** 吉凶悔吝着色：吉/亨/利/贞 用主题强调色，凶用主题红，害/悔/吝 用朱砂次级色 */
    private fun resultColor(result: String?): Int = when (result) {
        "吉", "亨", "利", "贞" -> R.color.app_accent
        "凶" -> R.color.bazi_red
        "害", "悔", "吝" -> R.color.school_accent
        else -> R.color.app_text_2
    }

    private companion object {
        /** 按住多久弹释义卡：低于此值视为点按（追卦），免得手上慢一点就变成抚盘 */
        const val PEEK_HOLD_MS = 340L

        /** 点按的最长时长；超过就算按住不动，交给抚盘 */
        const val TAP_MS = 420L

        /** 按下后位移超过该值即判定为滑动，取消追卦与释义 */
        const val MOVE_SLOP_DP = 10f

        /** 追卦链最多四步：再多会绕成一团，从当前这一步重开 */
        const val MAX_CHAIN = 4

        /** 归藏动画每步停留多久 */
        const val STEP_MS = 1100L

        /** 最后一步（重卦合成）多留一会儿再收 */
        const val FINAL_HOLD_MS = 2600L
    }
}
