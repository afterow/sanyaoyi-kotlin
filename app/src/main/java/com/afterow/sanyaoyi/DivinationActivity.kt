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
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.pageFrag.Page1Fragment
import com.afterow.sanyaoyi.pageFrag.Page2Fragment
import com.afterow.sanyaoyi.pageFrag.Page3Fragment
import com.afterow.sanyaoyi.databinding.ActivityDivinationBinding
import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.ScreenshotUtils
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import kotlin.math.absoluteValue

class DivinationActivity : AppCompatActivity() {

    companion object {
        /** 排盘结果长度：十二宫 + 本卦、变卦、互本、互变 */
        const val RESULT_SIZE = GuaCalculator.RESULT_SIZE

        const val EXTRA_LIST_DATA = "listData"
        const val EXTRA_YAOBIAN_LIST = "yaobianList"
        const val EXTRA_SOURCE = "source"

        /** 起卦方式：随机起卦 */
        const val SOURCE_RANDOM = "random"

        /** 起卦方式：报数起卦 */
        const val SOURCE_COUNTING = "counting"

        /** 起卦方式：指定排盘 */
        const val SOURCE_MANUAL = "manual"

        /**
         * 构造排盘页的启动 Intent，随机、报数、指定三种起卦方式共用。
         * @param lines 三爻阴阳，从下往上排列
         * @param changingLines 动爻位置列表，0 为最下爻
         * @param source 起卦方式，取值见 [SOURCE_RANDOM]、[SOURCE_COUNTING]、[SOURCE_MANUAL]
         */
        fun createIntent(
            context: Context,
            lines: List<Int>,
            changingLines: List<Int>,
            source: String
        ): Intent = Intent(context, DivinationActivity::class.java).apply {
            putExtra(EXTRA_LIST_DATA, lines.joinToString(","))
            putExtra(EXTRA_YAOBIAN_LIST, changingLines.joinToString(","))
            putExtra(EXTRA_SOURCE, source)
        }

        private fun sourceLabel(source: String?): String = when (source) {
            SOURCE_RANDOM -> "随机起卦"
            SOURCE_COUNTING -> "报数起卦"
            else -> "指定排盘"
        }

        private const val LEFT_VIBRATION_AMPLITUDE = 255
        private const val RIGHT_VIBRATION_AMPLITUDE = 180
        private val VIBRATION_PATTERN = longArrayOf(0, 80, 50, 60)
    }

    private var previousPosition = -1

    private lateinit var binding: ActivityDivinationBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState);

        // 初始化视图绑定
        binding = ActivityDivinationBinding.inflate(layoutInflater);
        setContentView(binding.root);

        // 显示本次排盘的起卦方式
        binding.sourceTextView.text = sourceLabel(intent.getStringExtra(EXTRA_SOURCE))

        // 获取当前时间
        val now = LocalDateTime.now();

        // 计算当前时间的八字
        val eightChar2 = SolarTime.fromYmdHms(
            now.year, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second
        ).lunarHour.eightChar;

        // 将八字显示在界面上
        binding.fourValuesTextView.text = eightChar2.toString();

        // 获取当前时间的农历时辰
        val lunarHour2 = SolarTime.fromYmdHms(
            now.year, now.monthValue, now.dayOfMonth,
            now.hour, now.minute, now.second
        ).lunarHour;

        // 将农历时辰显示在界面上
        binding.lunarDateTextView.text = lunarHour2.toString();

        // 将公历时间显示在界面上
        binding.gregorianDateTextView.text = now.toString();

        // 设置沉浸式底部导航栏
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView);
            windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView);
            windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars());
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
        // 设置滑动速度
        try {
            val recyclerViewField = ViewPager2::class.java.getDeclaredField("mRecyclerView")
            recyclerViewField.isAccessible = true
            val recyclerView = recyclerViewField.get(viewPager) as RecyclerView
            val touchSlopField = RecyclerView::class.java.getDeclaredField("mTouchSlop")
            touchSlopField.isAccessible = true
            val touchSlop = touchSlopField.get(recyclerView) as Int
            touchSlopField.set(recyclerView, touchSlop * 2) // 减慢滑动速度
        } catch (e: Exception) {
            e.printStackTrace()
        }
        val viewPagerAdapter = ViewPagerAdapter(this)
        viewPager.adapter = viewPagerAdapter

        // 设置保存按钮的点击事件
        val saveButton: Button = findViewById(R.id.save_button2)
        val scrollView1: LinearLayout = findViewById(R.id.scrollView1)  // 需要保存为图片的视图

        saveButton.setOnClickListener {
            // 捕获并显示屏幕截图
            val fragment = viewPagerAdapter.createFragment(viewPager.currentItem)
            val scrollView2: View = fragment.requireView().findViewById(R.id.scrollView2)
            ScreenshotUtils.captureAndShowScreenshot(this, scrollView1, scrollView2, fileName = now.toString())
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
