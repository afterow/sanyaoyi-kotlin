package com.afterow.sanyaoyi.tabs

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.BaziActivity
import com.afterow.sanyaoyi.CountingActivity
import com.afterow.sanyaoyi.DivinationActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.SelectActivity
import com.afterow.sanyaoyi.TimeScheduleActivity
import com.afterow.sanyaoyi.data.GuaGlyphPrefs
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.databinding.FragmentHomeTabBinding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.GuaElementColor
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.BaguaSymbol
import com.afterow.sanyaoyi.utils.HeroCardText
import com.afterow.sanyaoyi.utils.RandomDivination
import com.tyme.solar.SolarTime
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.util.Date
import java.util.Locale

/**
 * 首页：当前时间、四柱八字与四种起卦入口
 */
class HomeTabFragment : Fragment(R.layout.fragment_home_tab) {

    private var _binding: FragmentHomeTabBinding? = null
    private val binding get() = requireNotNull(_binding) { "HomeTabFragment 的 binding 仅在视图生命周期内可用" }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeTabBinding.bind(view)

        binding.apply {
            refreshNow()
            applyGuaGlyph()
            applyHeroType()

            // 标题区即「三爻以卦的形式」的开关：文字 + 卦符 → 仅卦符 → 文字
            titleBlock.setOnClickListener {
                val next = GuaGlyphPrefs.next(GuaGlyphPrefs.mode(requireContext()))
                GuaGlyphPrefs.setMode(requireContext(), next)
                applyGuaGlyph()
                Toast.makeText(
                    requireContext(),
                    "卦符：${GuaGlyphPrefs.label(next)}",
                    Toast.LENGTH_SHORT
                ).show()
            }

            baziHeader.setOnClickListener {
                startActivity(BaziActivity.createIntent(requireContext(), LocalDateTime.now()))
            }

            textViewPaiPan.setOnClickListener {
                startActivity(Intent(requireContext(), SelectActivity::class.java))
            }

            textViewTime.setOnClickListener {
                startActivity(Intent(requireContext(), TimeScheduleActivity::class.java))
            }

            textViewBaoShu.setOnClickListener {
                startActivity(Intent(requireContext(), CountingActivity::class.java))
            }

            textViewRandom.setOnClickListener {
                val (draw, result) = RandomDivination.cast()
                if (result.size >= DivinationActivity.RESULT_SIZE) {
                    Toast.makeText(
                        requireContext(),
                        "随机起卦：${result[GuaCalculator.INDEX_MAN_GUA]} 之 " +
                            result[GuaCalculator.INDEX_BIAN_GUA],
                        Toast.LENGTH_SHORT
                    ).show()
                }
                startActivity(
                    DivinationActivity.createIntent(
                        requireContext(),
                        draw.lines,
                        listOf(draw.changingLine),
                        source = RecordSource.RANDOM,
                        // 九爻三才卦序：随机三卦（上/中/下），覆盖全部 512 卦
                        jiuyaoCodes = draw.jiuyaoCodes
                    )
                )
            }

        }
    }

    /** 标题区按偏好显示：八卦行与「三爻易」各自显隐，切换即时生效 */
    private fun applyGuaGlyph() {
        val mode = GuaGlyphPrefs.mode(requireContext())
        val colored = GuaGlyphPrefs.elementColorEnabled(requireContext())
        binding.baguaRow.isVisible = mode != GuaGlyphPrefs.MODE_TEXT
        binding.appTitle.isVisible = mode != GuaGlyphPrefs.MODE_SYMBOL
        if (mode == GuaGlyphPrefs.MODE_SYMBOL) {
            // 仅卦符：两行八卦徽记顶替标题，字号放大当主视觉
            binding.baguaRow.text = paintGlyph(BaguaSymbol.GRID, colored)
            binding.baguaRow.textSize = 27f
            binding.baguaRow.letterSpacing = 0.22f
            binding.baguaRow.setTextColor(AppColors.c(R.color.app_text))
        } else {
            binding.baguaRow.text = paintGlyph(BaguaSymbol.ALL, colored)
            binding.baguaRow.textSize = 15f
            binding.baguaRow.letterSpacing = 0.32f
            binding.baguaRow.setTextColor(AppColors.c(R.color.app_text_2))
        }
    }

    /** 开启五行上色时逐个符号着色，关闭时保持原墨色 */
    private fun paintGlyph(text: String, colored: Boolean): CharSequence =
        if (colored) GuaElementColor.paint(text) else text

    /** 时间、四柱、节气与双环时钟：每分钟对齐刷新一次 */
    private fun refreshNow(b: FragmentHomeTabBinding = binding) {
        val now = LocalDateTime.now()
        val solarTime = SolarTime.fromYmdHms(
            now.year, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second
        )
        val eightChar = solarTime.lunarHour.eightChar.toString().replace(" ", "")
        val chars = eightChar.toList()
        b.apply {
            niangan.text = chars[0].toString()
            yuegan.text = chars[2].toString()
            rigan.text = chars[4].toString()
            shigan.text = chars[6].toString()
            nianzhi.text = chars[1].toString()
            yuezhi.text = chars[3].toString()
            rizhi.text = chars[5].toString()
            shizhi.text = chars[7].toString()

            val nowDate = Date()
            dateTextView.text = dateFormat().format(nowDate)
            timeTextView.text = TIME_FORMAT.format(nowDate)
            clockView.setTime(now.hour, now.minute)

            // 四柱被拆成八个单字格，读屏会把「丙午庚申…」念成一串单字，补一条整句描述
            baziHeader.contentDescription =
                "当前四柱 $eightChar，${dateTextView.text} ${timeTextView.text}，点击进入八字排盘"
        }
    }

    /**
     * 四柱卡字号钳制：卡高固定 224dp，系统字号调到 1.5～2.0 倍时
     * 时间与日期会把右侧四柱顶开，所以卡面文字最多放大 15%，日期单行省略。
     */
    private fun applyHeroType() {
        val b = _binding ?: return
        HeroCardText.cap(b.timeTextView, SP_TIME)
        HeroCardText.cap(b.dateTextView, SP_DATE)
        listOf(b.niangan, b.yuegan, b.rigan, b.shigan, b.nianzhi, b.yuezhi, b.rizhi, b.shizhi)
            .forEach { HeroCardText.cap(it, SP_PILLAR) }
    }

    /** 页头日期格式：按偏好决定要不要带星期 */
    private fun dateFormat(): SimpleDateFormat =
        if (PaipanPrefs.headerWeekday(requireContext())) DATE_FORMAT else DATE_FORMAT_ONLY

    /** 对齐到下一个整分钟再刷新，避免累积漂移 */
    private val minuteTicker = object : Runnable {
        override fun run() {
            val b = _binding ?: return
            refreshNow(b)
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L)
            b.root.postDelayed(this, delay)
        }
    }

    override fun onResume() {
        super.onResume()
        // 从偏好设置页改完「显示星期」回来时，日期当场刷新
        _binding?.let { refreshNow(it) }
        _binding?.root?.let {
            it.removeCallbacks(minuteTicker)
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L)
            it.postDelayed(minuteTicker, delay)
        }
    }

    override fun onPause() {
        super.onPause()
        _binding?.root?.removeCallbacks(minuteTicker)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        /** 每分钟刷新一次，格式化器复用，避免每分钟 new 两个 SimpleDateFormat */
        val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd  EEEE", Locale.CHINA)

        /** 关掉「显示星期」后的日期格式 */
        val DATE_FORMAT_ONLY = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        val TIME_FORMAT = SimpleDateFormat("HH:mm", Locale.CHINA)

        // 四柱卡各段设计字号（sp），与 fragment_home_tab.xml / HomeBaziChar 样式一致
        private const val SP_TIME = 34f
        private const val SP_DATE = 13f
        private const val SP_PILLAR = 18f
    }

}