package com.afterow.sanyaoyi.pageFrag

import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
 */
class Page1Fragment : Fragment() {

    private lateinit var binding: FragmentPage1Binding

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
        val mode = GuaGlyphPrefs.mode(requireContext())

        // 将计算结果显示在界面上
        val textViews1 = arrayOf(
            binding.gong1, binding.gong2, binding.gong3, binding.gong4,
            binding.gong5, binding.gong6, binding.gong7, binding.gong8,
            binding.gong9, binding.gong10, binding.gong11, binding.gong12
        )
        val center = arrayOf(
            binding.manGua to four?.getOrNull(0),
            binding.bianGua to four?.getOrNull(1),
            binding.huBen to four?.getOrNull(2),
            binding.huBian to four?.getOrNull(3)
        )
        val colored = GuaGlyphPrefs.elementColorEnabled(requireContext())
        center.forEachIndexed { i, (cell, gua) ->
            cell.text = guaText(result[GuaCalculator.INDEX_MAN_GUA + i], gua, mode)
            if (mode == GuaGlyphPrefs.MODE_SYMBOL) {
                // 仅卦符：放大到 32sp；开启五行上色时取该卦的五行色，否则用主墨色
                cell.textSize = 32f
                val glyphColor = if (colored && gua != null) {
                    BaguaSymbol.element(gua.lines)?.let { GuaElementColor.color(it) }
                } else null
                cell.setTextColor(glyphColor ?: AppColors.c(R.color.app_text))
            }
        }
        for (i in textViews1.indices) {
            textViews1[i].text = result[i]
        }
    }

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
                val colored = GuaGlyphPrefs.elementColorEnabled(requireContext())
                val glyphColor = if (colored && gua != null) {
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
}