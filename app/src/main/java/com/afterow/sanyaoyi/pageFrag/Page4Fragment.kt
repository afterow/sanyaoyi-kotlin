package com.afterow.sanyaoyi.pageFrag

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.XiaoChengTuCalculator
import com.afterow.sanyaoyi.widgets.XiaoChengWheelView
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 第四页：小成图排盘（传统小成图排盘体系）。
 *
 * 天地数 → 九宫装盘（本卦/之卦/互卦/中宫归藏）→ 阖辟往来四象判吉凶。
 * 本页为纯展示页，卦序由起卦方式决定：
 *   1) 显式传入 xiaochengCodes（四天地数）；
 *   2) jiuyaoCodes（三先天数）按三数转天地数展开；
 *   3) 排盘时间按文档三才数时间起法（LunarUtils 三才数 → 先天序 → 天地数）；
 *   4) 当前时间兜底。
 * 底部标注本次所用的起卦方式。
 */
class Page4Fragment : Fragment() {

    private lateinit var root: View
    private val cells = mutableMapOf<Int, TextView>()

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

        val numbers = initialNumbers()

        // 盘面形态：方框九宫 / 圆形洛书盘，二选一显示（样式在排盘配置里切换）
        val wheel = PaipanPrefs.xiaochengWheel(requireContext())
        root.findViewById<View>(R.id.xctBox).visibility = if (wheel) View.GONE else View.VISIBLE
        root.findViewById<View>(R.id.xctWheel).visibility = if (wheel) View.VISIBLE else View.GONE

        render(numbers)
        renderSource()
        renderRelationRules()
    }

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
        val chart = XiaoChengTuCalculator.chart(numbers)
        if (chart == null) {
            root.findViewById<TextView>(R.id.xctTitle).text = "小成图排盘"
            root.findViewById<TextView>(R.id.xctSubtitle).text = "暂无有效的卦序"
            return
        }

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
        val wheel = root.findViewById<XiaoChengWheelView>(R.id.xctWheel) ?: return
        wheel.cells = chart.palaces.map { palace ->
            val isCenter = palace.hexName != null
            XiaoChengWheelView.Cell(
                number = palace.number,
                head = if (isCenter) "中宫" else "${palace.position}${palace.number}",
                name = if (isCenter) palace.hexName!! else palace.tianPan.name,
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
     * 渲染单个宫位：突出卦名与爻象，来源/吉凶压成一行小字。
     * 中宫显示六爻重卦名与六爻，其余宫显示天盘卦名与三爻。
     */
    private fun renderPalace(cell: TextView, palace: XiaoChengTuCalculator.Palace) {
        val isCenter = palace.hexName != null
        val head = "${palace.position}${palace.number}"
        val result = palace.relation?.result

        val body = if (isCenter) {
            // 中宫：重卦名 + 归藏标注，六爻与上下卦在中宫说明卡片展示，避免格内溢出
            "$head\n${palace.hexName}\n归藏重卦\n中宫"
        } else {
            // 其余宫：卦名 + 竖排三爻 + 来源·吉凶
            // linesTopFirst 把「下→上」的存储序翻成屏幕序，否则兑会画成巽、震会画成艮
            val yao = palace.linesTopFirst().joinToString("\n") { if (it == 1) "━━━" else "━ ━" }
            val foot = buildString {
                append(palace.source)
                if (result != null) append("·$result")
            }
            "$head\n${palace.tianPan.name}\n$yao\n$foot"
        }

        cell.text = body
        cell.setTextColor(AppColors.c(resultColor(result)))
    }

    /** 吉凶悔吝着色：吉/亨/利/贞 用主题强调色，凶用主题红，害/悔/吝 用朱砂次级色 */
    private fun resultColor(result: String?): Int = when (result) {
        "吉", "亨", "利", "贞" -> R.color.app_accent
        "凶" -> R.color.bazi_red
        "害", "悔", "吝" -> R.color.school_accent
        else -> R.color.app_text_2
    }
}
