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
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.pageFrag.Page1Fragment
import com.afterow.sanyaoyi.pageFrag.Page2Fragment
import com.afterow.sanyaoyi.pageFrag.Page3Fragment
import com.afterow.sanyaoyi.databinding.ActivityDivinationBinding
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.SolarTermBackground
import com.afterow.sanyaoyi.utils.ScreenshotUtils
import com.tyme.solar.SolarTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

        /** 测试注入：让卦例入库的 IO 切到主线程同步执行，便于断言；生产为 null 走 IO 线程池 */
        var testSaveDispatcher: kotlinx.coroutines.CoroutineDispatcher? = null
    }

    private var previousPosition = -1

    private lateinit var binding: ActivityDivinationBinding

    /** 本次排盘所用时间，保存卦例时一并写入 */
    private lateinit var chartTime: LocalDateTime

    /** 本页已保存的卦例 id：>0 表示再次保存走更新，避免重复插入 */
    private var savedRecordId: Long = 0L

    /** 记录手势状态：在卦盘上滑 / 长按中心弹出记录浮窗；放在 Activity 顶层捕获，避开 ViewPager2 的事件消费 */
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var gestureFired = false
    private val gestureHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val recordLongPressRunnable = Runnable {
        if (!gestureFired) {
            gestureFired = true
            openRecordSheet()
        }
    }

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

        // 显示系统状态栏/导航栏（不再隐藏；配合布局 fitsSystemWindows 让内容避开状态栏）
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            show(WindowInsetsCompat.Type.systemBars())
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

        // 分享入口：节气卡右上角箭头图标（透明底），点击分享卦象
        binding.cardShareButton.setOnClickListener { shareChart() }

        // AI 解卦：把当前卦象组装成 prompt 交 AI 解读
        binding.aiDivinationButton.setOnClickListener { openAiReading() }

        // 记录浮窗由 Activity.dispatchTouchEvent 顶层捕获：卦盘上滑 / 长按卦盘中心
    }

    /** 组装当前卦象的结构化数据，交给 AI 解读浮窗 */
    private fun openAiReading() {
        val lines = intent.getStringExtra(EXTRA_LIST_DATA)
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
        val changing = intent.getStringExtra(EXTRA_YAOBIAN_LIST)
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
        if (lines.size < 3) {
            android.widget.Toast.makeText(this, "卦象数据异常，无法解读", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val result = com.afterow.sanyaoyi.utils.GuaCalculator().toggleElement(lines, changing)
        if (result.size < com.afterow.sanyaoyi.utils.GuaCalculator.RESULT_SIZE) {
            android.widget.Toast.makeText(this, "卦象数据异常，无法解读", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        // 四柱用当前页头已算好的八字（八个字），直接取展示文本
        val stemText = binding.stemRowText.text?.toString().orEmpty().replace("  ", " ")
        val branchText = binding.branchRowText.text?.toString().orEmpty().replace("  ", " ")
        val pillarText = stemText.split(" ").zip(branchText.split(" "))
            .take(4).joinToString(" ") { (s, b) -> "$s$b" }
        val savedId = savedRecordId

        // 若本卦例已保存，在 IO 线程取回所问之事作为解读背景；否则跳过
        lifecycleScope.launch {
            val question = if (savedId > 0) withContext(Dispatchers.IO) {
                runCatching {
                    com.afterow.sanyaoyi.data.AppDatabase.get(applicationContext)
                        .recordDao().getAll().firstOrNull { it.id == savedId }?.question
                }.getOrNull().orEmpty()
            } else ""

            val prompt = com.afterow.sanyaoyi.data.AiPrompts.buildGuaPrompt(
                question = question,
                benGua = result[GuaCalculator.INDEX_MAN_GUA],
                bianGua = result[GuaCalculator.INDEX_BIAN_GUA],
                huBen = result[GuaCalculator.INDEX_HU_BEN],
                huBian = result[GuaCalculator.INDEX_HU_BIAN],
                lines = lines.map { if (it % 2 == 0) 0 else 1 },
                changingLines = changing,
                pillars = pillarText
            )
            AiResultSheet.open(
                this@DivinationActivity,
                title = "AI 解卦 · ${result[GuaCalculator.INDEX_MAN_GUA]}之${result[GuaCalculator.INDEX_BIAN_GUA]}",
                systemPrompt = com.afterow.sanyaoyi.data.AiPrompts.SYSTEM_GUA,
                userPrompt = prompt
            )
        }
    }

    /** 生成卦象长图并进入内置预览页（与八字页「分享命盘」同一页） */
    private fun shareChart() {
        val viewPager = findViewById<ViewPager2>(R.id.viewPager)
        val fragment = (viewPager.adapter as ViewPagerAdapter).createFragment(viewPager.currentItem)
        val scrollView2: View = fragment.requireView().findViewById(R.id.scrollView2)
        val scrollView1: View = findViewById(R.id.scrollView1)
        ScreenshotUtils.captureAndPreview(
            this, scrollView1, scrollView2,
            title = "卦象预览",
            savePrefix = "三爻卦",
            chooserLabel = "分享卦象"
        )
    }

    /**
     * 在 Activity 最顶层捕获触摸，绕开 ViewPager2 内部 RecyclerView 对事件的消费。
     * 只「观察」不消费：始终返回 super，左右翻页/点击等原有交互完全不受影响。
     * - 长按卦盘中心区域（中心 50% 宽高）→ 展开/收起记录
     * - 在卦盘上向上滑（纵向为主）→ 展开/收起记录
     */
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        observeRecordGesture(event)
        return super.dispatchTouchEvent(event)
    }

    private fun observeRecordGesture(event: android.view.MotionEvent) {
        val vp: View = findViewById(R.id.viewPager) ?: return
        if (vp.width == 0 || vp.height == 0) return
        // 用屏幕绝对坐标：rawX/rawY 与 getLocationOnScreen 同一坐标系，真机上不会因窗口/insets 产生偏差
        val loc = IntArray(2)
        vp.getLocationOnScreen(loc)
        val x = event.rawX - loc[0]
        val y = event.rawY - loc[1]
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                gestureDownX = x
                gestureDownY = y
                gestureFired = false
                // 整个卦盘区域长按都能触发（真机命中率优先）；越靠中心越符合直觉
                val inGua = x in 0f..vp.width.toFloat() && y in 0f..vp.height.toFloat()
                if (inGua) {
                    gestureHandler.removeCallbacks(recordLongPressRunnable)
                    gestureHandler.postDelayed(recordLongPressRunnable, android.view.ViewConfiguration.getLongPressTimeout().toLong())
                }
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!gestureFired) {
                    val dx = x - gestureDownX
                    val dy = y - gestureDownY
                    // 向上滑超过 48px 且纵向为主 → 展开/收起，取消长按
                    if (dy < -48 && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                        gestureFired = true
                        gestureHandler.removeCallbacks(recordLongPressRunnable)
                        openRecordSheet()
                    }
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                gestureHandler.removeCallbacks(recordLongPressRunnable)
            }
        }
    }

    /** 手势触发时的短震动反馈，便于确认已命中 */
    private fun gestureFeedback() {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            }
            if (vib?.hasVibrator() == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(35, 120))
            }
        } catch (_: Exception) { }
    }

    /** 弹出记录编辑浮窗：不再内嵌面板、不压缩节气卡，从根源避免输入法挤压卦盘 */
    private fun openRecordSheet() {
        gestureFeedback()
        val lines = intent.getStringExtra(EXTRA_LIST_DATA)
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
        val changing = intent.getStringExtra(EXTRA_YAOBIAN_LIST)
            ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
        if (lines.size != 3) {
            Toast.makeText(this, "起卦数据不完整", Toast.LENGTH_SHORT).show()
            return
        }
        RecordEditorSheet.create(
            this, lines, changing, chartTime,
            intent.getStringExtra(EXTRA_SOURCE) ?: RecordSource.MANUAL,
            existingId = savedRecordId
        ) { saved ->
            // 浮窗保存/删除后回传 id：保存记住以便再次编辑同一条，删除则清零
            savedRecordId = saved
        }.show()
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
