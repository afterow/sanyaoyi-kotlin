package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.pageFrag.Page1Fragment
import com.afterow.sanyaoyi.pageFrag.Page2Fragment
import com.afterow.sanyaoyi.pageFrag.Page3Fragment
import com.afterow.sanyaoyi.databinding.ActivityDivinationBinding
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.SolarTermBackground
import com.afterow.sanyaoyi.utils.ScreenshotUtils
import com.tyme.solar.SolarTime
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.absoluteValue

class DivinationActivity : AppCompatActivity() {

    companion object {
        /** 排盘结果长度：十二宫 + 本卦、变卦、互本、互变 */
        const val RESULT_SIZE = GuaCalculator.RESULT_SIZE

        const val EXTRA_LIST_DATA = "listData"
        const val EXTRA_YAOBIAN_LIST = "yaobianList"

        /** 可选：按指定时间排盘时传入的时间，未传则使用当前时间 */
        const val EXTRA_DATETIME = "dateTime"

        /** 可选：起卦方式，用于卦例列表展示 */
        const val EXTRA_SOURCE = "source"

        /**
         * 构造排盘页的启动 Intent，随机、报数、指定三种起卦方式共用。
         * @param lines 三爻阴阳，从下往上排列
         * @param changingLines 动爻位置列表，0 为最下爻
         * @param dateTime 排盘所用时间；传入后页头按该时间显示八字，不传则用当前时间
         * @param source 起卦方式，默认按手选爻起卦
         */
        fun createIntent(
            context: Context,
            lines: List<Int>,
            changingLines: List<Int>,
            dateTime: LocalDateTime? = null,
            source: String = RecordSource.MANUAL
        ): Intent = Intent(context, DivinationActivity::class.java).apply {
            putExtra(EXTRA_LIST_DATA, lines.joinToString(","))
            putExtra(EXTRA_YAOBIAN_LIST, changingLines.joinToString(","))
            putExtra(EXTRA_SOURCE, source)
            if (dateTime != null) {
                putExtra(EXTRA_DATETIME, dateTime.toString())
            }
        }

        private const val LEFT_VIBRATION_AMPLITUDE = 255
        private const val RIGHT_VIBRATION_AMPLITUDE = 180
        private val VIBRATION_PATTERN = longArrayOf(0, 80, 50, 60)
    }

    private var previousPosition = -1

    private lateinit var binding: ActivityDivinationBinding

    /** 本次排盘所用时间，保存卦例时一并写入 */
    private lateinit var chartTime: LocalDateTime

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState);

        // 初始化视图绑定
        binding = ActivityDivinationBinding.inflate(layoutInflater);
        setContentView(binding.root);

        // 指定时间排盘时使用传入时间，否则使用当前时间
        val now = intent.getStringExtra(EXTRA_DATETIME)
            ?.let { value -> runCatching { LocalDateTime.parse(value) }.getOrNull() }
            ?: LocalDateTime.now()
        chartTime = now

        // 当前时刻与所在节气：水墨图、节气名与第几天，四柱按主页排成上下两行
        val solarTime = SolarTime.fromYmdHms(
            now.year, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second
        )
        val eightChar2 = solarTime.lunarHour.eightChar
        val term = solarTime.term
        val today = LocalDate.of(now.year, now.monthValue, now.dayOfMonth)
        val termDate = LocalDate.of(term.solarDay.year, term.solarDay.month, term.solarDay.day)
        val termDay = (java.time.temporal.ChronoUnit.DAYS.between(termDate, today) + 1).toInt()

        binding.termImageView.setImageResource(SolarTermBackground.res(term.name))
        binding.termNameText.text = term.name
        binding.termDayText.text = "第 $termDay 天"

        val pillars = listOf(eightChar2.year, eightChar2.month, eightChar2.day, eightChar2.hour)
        binding.stemRowText.text = pillars.joinToString("  ") { it.heavenStem.name }
        binding.branchRowText.text = pillars.joinToString("  ") { it.earthBranch.name }

        val lunarRaw = solarTime.lunarHour.toString()
        val lunarDayPart = lunarRaw.substringAfter("年").removeSuffix("时").dropLast(2)
            .ifBlank { lunarRaw }
        binding.lunarDateTextView.text = "农历$lunarDayPart"

        binding.timeText.text = now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        binding.gregorianDateTextView.text = now.format(
            java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日  EEEE", java.util.Locale.CHINA)
        )

        // 设置沉浸式底部导航栏（WindowCompat 已做版本兼容）
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        val viewPager = findViewById<ViewPager2>(R.id.viewPager);
        // 获取震动服务
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        // 设置滑动监听
        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {

            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                
                // 计算滑动方向 0:初始 1:向右 2:向左
                val direction = when {
                    previousPosition == -1 -> 0
                    position > previousPosition -> 2
                    else -> 1
                }
                previousPosition = position

                // 根据方向调整震动强度
                if (vibrator?.hasVibrator() == true) {
                    val amplitudes = when (direction) {
                        2 -> intArrayOf(0, LEFT_VIBRATION_AMPLITUDE, 0, LEFT_VIBRATION_AMPLITUDE/2)
                        else -> intArrayOf(0, RIGHT_VIBRATION_AMPLITUDE, 0, RIGHT_VIBRATION_AMPLITUDE/2)
                    }

                    vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, amplitudes, -1))
                }
            }

        })
        // 设置过渡动画
        viewPager.setPageTransformer(ZoomOutPageTransformer())
        val viewPagerAdapter = ViewPagerAdapter(this)
        viewPager.adapter = viewPagerAdapter

        // 点击页头日期或八字，进入对应的八字排盘
        val openBazi = View.OnClickListener {
            startActivity(BaziActivity.createIntent(this, chartTime))
        }
        binding.termInfoBlock.setOnClickListener(openBazi)
        binding.termImageView.setOnClickListener(openBazi)

        // 设置保存按钮的点击事件
        val saveButton: Button = findViewById(R.id.save_button2)

        saveButton.setOnClickListener {
            // 生成长图后进入内置预览页（与八字页「分享命盘」同一页），
            // 用户可先看清内容再保存到相册或系统分享，返回直接回本页。
            val fragment = viewPagerAdapter.createFragment(viewPager.currentItem)
            val scrollView2: View = fragment.requireView().findViewById(R.id.scrollView2)
            val scrollView1: View = findViewById(R.id.scrollView1)
            ScreenshotUtils.captureAndPreview(
                this, scrollView1, scrollView2,
                title = "卦象预览",
                savePrefix = "三爻卦",
                chooserLabel = "分享卦象"
            )
        }

        binding.saveRecordButton.setOnClickListener {
            val lines = intent.getStringExtra(EXTRA_LIST_DATA)
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
            val changing = intent.getStringExtra(EXTRA_YAOBIAN_LIST)
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
            if (lines.size != 3) {
                Toast.makeText(this, "起卦数据不完整", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    RecordDetailActivity.createNewIntent(
                        this,
                        lines,
                        changing,
                        chartTime,
                        intent.getStringExtra(EXTRA_SOURCE) ?: RecordSource.MANUAL
                    )
                )
            }
        }
    }
}

class ViewPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {
    private val fragments = listOf(
        Page1Fragment(),
        Page2Fragment(),
        Page3Fragment()
    )

    override fun getItemCount(): Int = fragments.size

    override fun createFragment(position: Int): Fragment = fragments[position]
}

// 添加ZoomOutPageTransformer类
class ZoomOutPageTransformer : ViewPager2.PageTransformer {
    private val minScale = 0.85f
    private val minAlpha = 0.5f

    override fun transformPage(view: View, position: Float) {
        view.apply {
            val pageWidth = width
            val pageHeight = height
            when {
                position < -1 -> {
                    alpha = 0f
                }
                position <= 1 -> {
                    val scaleFactor = minScale.coerceAtLeast(1 - position.absoluteValue)
                    val vertMargin = pageHeight * (1 - scaleFactor) / 2
                    val horzMargin = pageWidth * (1 - scaleFactor) / 2
                    translationX = if (position < 0) {
                        horzMargin - vertMargin / 2
                    } else {
                        horzMargin + vertMargin / 2
                    }

                    scaleX = scaleFactor
                    scaleY = scaleFactor

                    alpha = (minAlpha +
                            (((scaleFactor - minScale) / (1 - minScale)) * (1 - minAlpha)))
                }
                else -> {
                    alpha = 0f
                }
            }
        }
    }

}
