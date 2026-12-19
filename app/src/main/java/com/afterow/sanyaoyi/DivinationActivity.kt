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
import com.afterow.sanyaoyi.pageFrag.Page4Fragment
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
         * 九爻排盘用的三才卦序（上/中/下，先天序 1-8），供页面三使用。
         * 报数起卦传三个报数归一后的卦序，时间起卦传三才数归一后的卦序。
         * 未传时页面三会尝试从 [EXTRA_LIST_DATA] 兜底推导。
         */
        const val EXTRA_JIUYAO_CODES = "jiuyaoCodes"

        /**
         * 小成图起卦的四个天地数（1-10），供页面四使用。
         * 前两个构成本卦上/下，后两个构成之卦上/下。未传时页面四会先由
         * [EXTRA_JIUYAO_CODES] 兜底推导，再退到默认例 1146。
         */
        const val EXTRA_XIAOCHENG_CODES = "xiaochengCodes"

        /**
         * 构造排盘页的启动 Intent，随机、报数、指定三种起卦方式共用。
         * @param lines 三爻阴阳，从下往上排列
         * @param changingLines 动爻位置列表，0 为最下爻
         * @param dateTime 排盘所用时间；传入后页头按该时间显示八字，不传则用当前时间
         * @param source 起卦方式，默认按手选爻起卦
         * @param jiuyaoCodes 九爻三才卦序（先天序 1-8），仅页面三使用；为空时兜底推导
         * @param xiaochengCodes 小成图四天地数，仅页面四使用；为空时兜底推导
         */
        fun createIntent(
            context: Context,
            lines: List<Int>,
            changingLines: List<Int>,
            dateTime: LocalDateTime? = null,
            source: String = RecordSource.MANUAL,
            jiuyaoCodes: List<Int>? = null,
            xiaochengCodes: List<Int>? = null
        ): Intent = Intent(context, DivinationActivity::class.java).apply {
            putExtra(EXTRA_LIST_DATA, lines.joinToString(","))
            putExtra(EXTRA_YAOBIAN_LIST, changingLines.joinToString(","))
            putExtra(EXTRA_SOURCE, source)
            if (dateTime != null) {
                putExtra(EXTRA_DATETIME, dateTime.toString())
            }
            if (jiuyaoCodes != null && jiuyaoCodes.size == 3) {
                putExtra(EXTRA_JIUYAO_CODES, jiuyaoCodes.joinToString(","))
            }
            if (xiaochengCodes != null && xiaochengCodes.size == 4) {
                putExtra(EXTRA_XIAOCHENG_CODES, xiaochengCodes.joinToString(","))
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

    /**
     * 记录手势状态：四个卦页面均可在「中宫」区域上下滑动唤出卦例记录。
     * - 页面 3/4 九宫盘：中宫格 cell5 / xct5；
     * - 页面 1/2 十二宫盘：取盘面容器中心 1/3 区域作为中宫。
     * 放在 Activity 顶层「观察」触摸，避开 ViewPager2 内部对事件的消费；不消费事件。
     */
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var gestureTracking = false   // 本次按下是否落在当前页的中宫区域内
    private var gestureFired = false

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

        // 记录浮窗由 Activity.dispatchTouchEvent 顶层捕获：四页均可在中宫区域上下滑动触发
    }

    /** 生成卦象长图并进入内置预览页（与八字页「分享命盘」同一页） */
    private fun shareChart() {
        val viewPager = findViewById<ViewPager2>(R.id.viewPager)
        val fragment = (viewPager.adapter as ViewPagerAdapter).createFragment(viewPager.currentItem)
        // 页面三九爻盘、页面四小成图盘各有独立九宫容器 id，避免与前两页 scrollView2 重名
        val chartViewId = when (viewPager.currentItem) {
            2 -> R.id.jiuyaoGrid
            3 -> R.id.xctGrid
            else -> R.id.scrollView2
        }
        val chartView: View = fragment.requireView().findViewById(chartViewId)
        val scrollView1: View = findViewById(R.id.scrollView1)
        ScreenshotUtils.captureAndPreview(
            this, scrollView1, chartView,
            title = "卦象预览",
            savePrefix = "三爻卦",
            chooserLabel = "分享卦象"
        )
    }

    /**
     * 在 Activity 最顶层捕获触摸，绕开 ViewPager2 内部 RecyclerView 对事件的消费。
     * 只「观察」不消费：始终返回 super，左右翻页/点击等原有交互完全不受影响。
     * 四个卦页面均可唤出，触发条件（全部满足）：按下点落在当前页「中宫」区域内
     * + 纵向滑动超过阈值且纵向为主。
     *  - 页面 3/4 九宫盘：中宫格 cell5 / xct5；
     *  - 页面 1/2 十二宫盘：取盘面容器中心 1/3 区域。
     */
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        observeRecordGesture(event)
        return super.dispatchTouchEvent(event)
    }

    /** 记录手势的纵向触发阈值（dp），真机按密度换算 */
    private val swipeThresholdPx: Float
        get() = 48f * (resources?.displayMetrics?.density ?: 1f)

    /**
     * 当前页「中宫」的屏幕矩形，用屏幕绝对坐标（rawX/rawY + getLocationOnScreen 同系），避免 insets 偏差。
     * 返回 [left, top, right, bottom]；当前页中宫 view 尚未布局时返回 null。
     */
    private fun centerRect(position: Int): FloatArray? {
        val centerId = when (position) {
            2 -> R.id.cell5   // 九爻盘九宫中宫
            3 -> R.id.xct5    // 小成图盘九宫中宫
            else -> 0         // 页面 1/2 十二宫盘无独立中宫格，用盘面中心
        }
        val containerId = when (position) {
            2 -> R.id.jiuyaoGrid
            3 -> R.id.xctGrid
            else -> R.id.scrollView2
        }
        // 优先用独立中宫格；其尚未布局（宽高为 0）时回退到盘面容器中心 1/3 区域
        val cell = if (centerId != 0) findViewById<View>(centerId) else null
        val useCell = cell != null && cell.width > 0 && cell.height > 0
        val anchor: View = if (useCell) cell!! else findViewById(containerId) ?: return null
        if (anchor.width == 0 || anchor.height == 0) return null

        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        return if (useCell) {
            // 九宫中宫格：按下点须落在该格内
            floatArrayOf(
                loc[0].toFloat(), loc[1].toFloat(),
                (loc[0] + anchor.width).toFloat(), (loc[1] + anchor.height).toFloat()
            )
        } else {
            // 十二宫盘 / 中宫格未布局：取盘面中心 1/3 宽高作为中宫
            val midX = loc[0] + anchor.width / 2f
            val midY = loc[1] + anchor.height / 2f
            val halfW = anchor.width / 6f
            val halfH = anchor.height / 6f
            floatArrayOf(midX - halfW, midY - halfH, midX + halfW, midY + halfH)
        }
    }

    private fun observeRecordGesture(event: android.view.MotionEvent) {
        val vp: ViewPager2 = findViewById(R.id.viewPager) ?: return
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                gestureFired = false
                gestureTracking = false
                val rect = centerRect(vp.currentItem) ?: return
                // 按下点必须落在当前页中宫区域内
                gestureTracking = event.rawX in rect[0]..rect[2] && event.rawY in rect[1]..rect[3]
                if (gestureTracking) {
                    gestureDownX = event.rawX
                    gestureDownY = event.rawY
                }
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (gestureTracking && !gestureFired) {
                    val dx = event.rawX - gestureDownX
                    val dy = event.rawY - gestureDownY
                    // 上滑或下滑超过阈值、且纵向位移为主 → 弹出记录
                    if (kotlin.math.abs(dy) >= swipeThresholdPx && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                        gestureFired = true
                        openRecordSheet()
                    }
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                gestureTracking = false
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
        Page3Fragment(),
        Page4Fragment()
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
