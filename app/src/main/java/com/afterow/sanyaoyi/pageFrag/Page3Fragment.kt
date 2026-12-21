package com.afterow.sanyaoyi.pageFrag

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.databinding.FragmentPage3Binding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.widgets.NineYaoWheelView
import com.afterow.sanyaoyi.utils.BAGUA_TABLE
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import com.afterow.sanyaoyi.utils.NineYaoPoems

/**
 * 第三页：三才八阵九爻排盘。
 *
 * 三个经卦（上/中/下）相叠成九爻，自下而上正对洛书九数，
 * 按洛书方位排布显示顺逆、主爻化解，并展示对应卦的解卦诗。
 */
class Page3Fragment : Fragment() {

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
    }

    private lateinit var binding: FragmentPage3Binding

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

        // 卦头：卦号 · 上中下三才卦名 · 门阵名
        binding.jiuyaoTitle.text = "${chart.code} · ${chart.upper.name}${chart.middle.name}${chart.lower.name}"
        binding.jiuyaoSubtitle.text = "${chart.upper.name}（上）· ${chart.middle.name}（中）· ${chart.lower.name}（下）　｜　${chart.arrayName}"

        // 九宫格：按洛书数把每位填到对应格子
        val cells = mapOf(
            1 to binding.cell1, 2 to binding.cell2, 3 to binding.cell3,
            4 to binding.cell4, 5 to binding.cell5, 6 to binding.cell6,
            7 to binding.cell7, 8 to binding.cell8, 9 to binding.cell9
        )
        chart.positions.forEach { pos ->
            cells[pos.number]?.let { cell -> renderPosition(cell, pos) }
        }

        // 盘面形态：方框九宫 / 圆形洛书盘，二选一显示（样式在排盘配置里切换）
        val wheel = PaipanPrefs.jiuyaoWheel(requireContext())
        binding.jiuyaoBox.visibility = if (wheel) View.GONE else View.VISIBLE
        binding.jiuyaoWheel.visibility = if (wheel) View.VISIBLE else View.GONE
        if (wheel) {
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
        }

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
