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
import com.afterow.sanyaoyi.pageFrag.Page3Fragment
import com.afterow.sanyaoyi.pageFrag.Page4Fragment
import com.afterow.sanyaoyi.databinding.ActivityDivinationBinding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.HeroCardText
import com.afterow.sanyaoyi.utils.SolarTermBackground
import com.afterow.sanyaoyi.utils.ScreenshotUtils
import com.afterow.sanyaoyi.widgets.PeekOverlay
import com.tyme.solar.SolarTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.absoluteValue

/**
 * 排盘结果页：承载一套完整卦盘（十二宫 + 本卦/变卦/互本/互变）与九爻、小成图等分页。
 *
 * 页面本身不参与起卦计算，只按 Intent 传入的起卦结果渲染；
 * 起卦方式、报数、时间等参数通过 EXTRA_* 透传，供卦例保存时记录来源。
 */
class DivinationActivity : AppCompatActivity() {

    companion object {
        /** 排盘结果长度：十二宫 + 本卦、变卦、互本、互变 */
        const val RESULT_SIZE = GuaCalculator.RESULT_SIZE

        /** 每次排盘都会刷新，格式化器提到伴生对象复用，避免重复构造 */
        val TIME_FMT: java.time.format.DateTimeFormatter =
            java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        val DATE_FMT: java.time.format.DateTimeFormatter =
            java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日  EEEE", java.util.Locale.CHINA)

        /** 关掉「显示星期」后的日期格式：只留年月日 */
        val DATE_FMT_NO_WEEKDAY: java.time.format.DateTimeFormatter =
            java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日", java.util.Locale.CHINA)

        // 节气卡各段的设计字号（sp），与 activity_divination.xml 里的 textSize 一致；
        // 运行时按 HeroCardText 钳制后设回去，保证系统字号放大也不撑爆固定卡高
        private const val SP_TIME = 22f
        private const val SP_DATE = 13f
        private const val SP_LUNAR = 12f
        private const val SP_TERM_NAME = 15f
        private const val SP_TERM_DAY = 11f
        private const val SP_PILLAR = 17f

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

    internal var previousPosition = -1

    private lateinit var binding: ActivityDivinationBinding

    /** 本次排盘所用时间，保存卦例时一并写入 */
    private lateinit var chartTime: LocalDateTime

    /** 本页已保存的卦例 id：>0 表示再次保存走更新，避免重复插入 */
    internal var savedRecordId: Long = 0L

    /**
     * 记录手势状态：四个卦页面均可在「中宫」区域上下滑动唤出卦例记录。
     * - 页面 3/4 九宫盘：中宫格 cell5 / xct5；
     * - 页面 1/2 十二宫盘：取盘面容器中心 1/3 区域作为中宫。
     * 放在 Activity 顶层「观察」触摸，避开 ViewPager2 内部对事件的消费；不消费事件。
     */
    internal var gestureDownX = 0f
    internal var gestureDownY = 0f
    internal var gestureTracking = false   // 本次按下是否落在当前页的中宫区域内
    internal var gestureFired = false

    // ---- 盘面手势状态（抚盘释义 / 双击或捏合换盘，见 DivinationBoardGesture.kt） ----
    internal var boardDownX = 0f
    internal var boardDownY = 0f
    internal var boardDownTime = 0L
    internal var boardTracking = false      // 本次按下是否落在盘面内
    internal var boardMoved = false         // 按下后是否已滑动（滑动即取消释义）
    internal var boardPeekShown = false     // 释义卡当前是否已弹出
    internal var boardPeekRunnable: Runnable? = null
    internal var boardPinchStart = 0f       // 双指初始指距，0 表示当前不是捏合
    internal var boardPinchFired = false    // 本次捏合是否已换过盘
    internal var boardTapTime = 0L          // 上一次点按的时间与落点，用于双击判定
    internal var boardTapX = 0f
    internal var boardTapY = 0f

    /** 盘面释义浮层：挂在 content 上，按住某一位时贴指显示 */
    internal val peekOverlay: PeekOverlay by lazy { PeekOverlay(this) }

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

        binding.timeText.text = now.format(TIME_FMT)
        applyHeaderDate(now)
        applyHeaderType()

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

                // 翻页时把未收的释义、未弹的按压一并作废，别让卡留在别的页上
                cancelBoardGesture()

                // 根据方向调整震动强度；排盘配置里关掉「切页震动」后不再触发
                if (com.afterow.sanyaoyi.paipan.PaipanPrefs.switchVibrate(this@DivinationActivity) &&
                    vibrator?.hasVibrator() == true
                ) {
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
        // 页面二九爻盘、页面三小成图盘各有独立九宫容器 id，避免与十二宫页 scrollView2 重名
        val chartViewId = when (viewPager.currentItem) {
            1 -> R.id.jiuyaoGrid
            2 -> R.id.xctGrid
            else -> R.id.scrollView2
        }
        val chartView: View = (fragment as Fragment).requireView().findViewById(chartViewId)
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
     * 三个卦页面均可唤出，触发条件（全部满足）：按下点落在当前页「中宫」区域内
     * + 纵向滑动超过阈值且纵向为主。
     *  - 页面 2/3 九宫盘：中宫格 cell5 / xct5；
     *  - 页面 1 十二宫盘：取盘面容器中心 1/3 区域。
     */
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        observeRecordGesture(event)
        observeBoardGesture(event)
        return super.dispatchTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        // 从偏好设置页改完「显示星期」回来时，页头日期当场刷新，不必等下次排盘
        if (::binding.isInitialized) applyHeaderDate(chartTime)
    }

    /** 页头日期：按偏好决定是否带「星期」；关掉后日期变短，给右侧四柱腾位置 */
    private fun applyHeaderDate(time: LocalDateTime) {
        val format = if (PaipanPrefs.headerWeekday(this)) DATE_FMT else DATE_FMT_NO_WEEKDAY
        binding.gregorianDateTextView.text = time.format(format)
    }

    /**
     * 页头卡字号钳制：卡高固定 150dp，系统字号调到 1.5～2.0 倍时不能让文字溢出，
     * 所以卡面文字按 [HeroCardText] 最多放大 15%，日期与农历单行省略。
     */
    private fun applyHeaderType() {
        HeroCardText.cap(binding.timeText, SP_TIME)
        HeroCardText.cap(binding.gregorianDateTextView, SP_DATE)
        HeroCardText.cap(binding.lunarDateTextView, SP_LUNAR)
        HeroCardText.cap(binding.termNameText, SP_TERM_NAME)
        HeroCardText.cap(binding.termDayText, SP_TERM_DAY)
        HeroCardText.cap(binding.stemRowText, SP_PILLAR)
        HeroCardText.cap(binding.branchRowText, SP_PILLAR)
    }

    override fun onDestroy() {
        // 浮层挂在 content 上，销毁前必须收掉，避免窗口泄漏
        peekOverlay.hide()
        super.onDestroy()
    }

    /** 记录手势的纵向触发阈值（dp），真机按密度换算 */
    internal val swipeThresholdPx: Float
        get() = 48f * (resources?.displayMetrics?.density ?: 1f)

    /**
     * 当前页「中宫」的屏幕矩形，用屏幕绝对坐标（rawX/rawY + getLocationOnScreen 同系），避免 insets 偏差。
     * 返回 [left, top, right, bottom]；当前页中宫 view 尚未布局时返回 null。
     */
    /** 弹出记录编辑浮窗：不再内嵌面板、不压缩节气卡，从根源避免输入法挤压卦盘 */
    internal fun openRecordSheet() {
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
