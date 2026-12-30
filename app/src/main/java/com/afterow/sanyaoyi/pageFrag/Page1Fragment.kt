package com.afterow.sanyaoyi.pageFrag

import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.data.GuaGlyphPrefs
import com.afterow.sanyaoyi.databinding.FragmentPage1Binding
import com.afterow.sanyaoyi.utils.BaguaSymbol
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.GuaElementColor
import com.afterow.sanyaoyi.utils.GuaInfo

/**
 * 排盘页第一屏：卦象主视图（上下卦、动爻与卦名）。
 *
 * 数据来自宿主 Activity 的 Intent（listData / yaobianList），本 Fragment 不持有排盘逻辑，
 * 只把结果铺到界面上；另外几屏（九爻、小成图…）由同级 Fragment 承担。
 *
 * 中央四卦（本卦 / 变卦 / 互本 / 互变）点按即切换「文字 → 文字 + 卦符 → 仅卦符」，
 * 与「我的 · 外观与排盘」里那一项是同一个偏好，切完四格当场重绘。
 */
class Page1Fragment : Fragment() {

    private lateinit var binding: FragmentPage1Binding

    /** 中央四格，点任意一枚都切换卦符形态 */
    private lateinit var centerCells: Array<TextView>

    /** 四卦名（本卦、变卦、互本、互变），与 [centerCells] 一一对应 */
    private var centerNames: List<String> = emptyList()

    /** 四卦卦象，用于按五行给卦符上色；取不到时为 null */
    private var centerGua: List<GuaInfo?> = emptyList()

    /** 当前卦符形态，点按后即时更新，不必每次重读偏好 */
    private var glyphMode = GuaGlyphPrefs.MODE_TEXT_SYMBOL

    /** 文字形态的原始字号（px）与颜色，从「仅卦符」切回来时还原 */
    private var baseTextSizePx = 0f
    private var baseTextColor = 0

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, 
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentPage1Binding.inflate(inflater)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 从 Intent 中获取 "listData" 字段的值
        val listString = requireActivity().intent.getStringExtra("listData")
        val yaobianList = requireActivity().intent.getStringExtra("yaobianList")

        // 将字符串转换为 MutableList<Int>
        val mutableList =
            listString?.split(",")?.mapNotNull { it.toIntOrNull() }?.toMutableList()
                ?: mutableListOf()

        val yaobianList2 = yaobianList?.split(",")?.mapNotNull { it.toIntOrNull() }?.toMutableList() ?: mutableListOf()

        // 计算卦象：结果给十二宫与四卦名，四卦另取爻线用于卦符
        val calculator = GuaCalculator()
        val result = calculator.toggleElement(mutableList,yaobianList2) // 传入动爻索引列表
        val four = calculator.fourGua(mutableList, yaobianList2)

        // 将计算结果显示在界面上
        val textViews1 = arrayOf(
            binding.gong1, binding.gong2, binding.gong3, binding.gong4,
            binding.gong5, binding.gong6, binding.gong7, binding.gong8,
            binding.gong9, binding.gong10, binding.gong11, binding.gong12
        )
        centerCells = arrayOf(binding.manGua, binding.bianGua, binding.huBen, binding.huBian)
        centerNames = List(centerCells.size) { result[GuaCalculator.INDEX_MAN_GUA + it] }
        centerGua = List(centerCells.size) { four?.getOrNull(it) }
        baseTextSizePx = binding.manGua.textSize
        baseTextColor = binding.manGua.currentTextColor
        glyphMode = GuaGlyphPrefs.mode(requireContext())

        for (i in textViews1.indices) {
            textViews1[i].text = result[i]
        }
        renderCenter()

        // 中央四卦即「卦名带不带卦符」的开关：点一下换一档，写回同一份偏好
        centerCells.forEach { cell ->
            cell.isClickable = true
            cell.setOnClickListener { cycleGlyphMode() }
        }
    }

    /** 按当前形态重绘中央四卦：文字 / 文字 + 卦符 / 仅卦符 */
    private fun renderCenter() {
        centerCells.forEachIndexed { i, cell ->
            val name = centerNames.getOrNull(i).orEmpty()
            val gua = centerGua.getOrNull(i)
            cell.text = guaText(name, gua, glyphMode)
            if (glyphMode == GuaGlyphPrefs.MODE_SYMBOL) {
                // 仅卦符：32sp 当主视觉；开启五行上色时取该卦的五行色，否则用主墨色
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
                val glyphColor = if (centerColored() && gua != null) {
                    BaguaSymbol.element(gua.lines)?.let { GuaElementColor.color(it) }
                } else null
                cell.setTextColor(glyphColor ?: AppColors.c(R.color.app_text))
            } else {
                cell.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseTextSizePx)
                cell.setTextColor(baseTextColor)
            }
            cell.contentDescription = "${CENTER_LABELS[i]} $name，点按切换文字或卦符"
        }
    }

    /** 切换下一档形态并当场重绘，提示当前档位 */
    private fun cycleGlyphMode() {
        val next = GuaGlyphPrefs.next(glyphMode)
        GuaGlyphPrefs.setMode(requireContext(), next)
        glyphMode = next
        renderCenter()
        Toast.makeText(requireContext(), "卦符：${GuaGlyphPrefs.label(next)}", Toast.LENGTH_SHORT)
            .show()
    }

    private fun centerColored(): Boolean = GuaGlyphPrefs.elementColorEnabled(requireContext())

    /**
     * 十二宫中央四卦的显示：按「卦符显示」偏好拼上卦符。
     *
     * 本页三爻体系只有单卦，故用三爻符号（乾 ☰ / 坎 ☵）；取不到卦时退回纯文字。
     * 文字 + 卦符态让名字与卦符同屏：名字在上、卦符另起一行并放大一档；
     * 开启五行上色时卦符取乾兑金/离火/震巽木/坎水/艮坤土，与十二宫地支角标同色系。
     */
    private fun guaText(name: String, gua: GuaInfo?, mode: Int): CharSequence {
        val glyph = gua?.let { BaguaSymbol.tri(it.lines) }.orEmpty()
        if (glyph.isEmpty()) return name
        return when (mode) {
            GuaGlyphPrefs.MODE_SYMBOL -> glyph
            GuaGlyphPrefs.MODE_TEXT_SYMBOL -> {
                val text = SpannableString("$name\n$glyph")
                val start = name.length + 1
                // 名字 17sp、卦符 27sp：格子只占十二宫的四分之一，按比例放大会被行高挤扁，用绝对字号更稳
                text.setSpan(AbsoluteSizeSpan(17, true), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                text.setSpan(AbsoluteSizeSpan(27, true), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val glyphColor = if (centerColored() && gua != null) {
                    BaguaSymbol.element(gua.lines)?.let { GuaElementColor.color(it) }
                } else null
                text.setSpan(
                    ForegroundColorSpan(glyphColor ?: AppColors.c(R.color.app_text)),
                    start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                text
            }
            else -> name
        }
    }

    private companion object {
        /** 中央四格的读屏标签，顺序与本卦、变卦、互本、互变一致 */
        val CENTER_LABELS = listOf("本卦", "变卦", "互本", "互变")
    }
}
