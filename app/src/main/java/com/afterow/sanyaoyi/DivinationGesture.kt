package com.afterow.sanyaoyi

import android.content.Context
import android.graphics.RectF
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.Insets
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.widgets.NineYaoWheelView

/**
 * 占卜页的「点中宫记录」手势：判定按下点是否落在当前页中宫，抬手时给出反馈。
 *
 * 从 [DivinationActivity] 拆出。手势只依赖三块页面的中宫区域与震动反馈。
 */

    internal fun DivinationActivity.centerRect(position: Int): FloatArray? {
        val centerId = when (position) {
            1 -> R.id.cell5   // 九爻盘九宫中宫
            2 -> R.id.xct5    // 小成图盘九宫中宫
            else -> 0         // 页面 1 十二宫盘无独立中宫格，用盘面中心
        }
        val containerId = when (position) {
            1 -> R.id.jiuyaoGrid
            2 -> R.id.xctGrid
            else -> R.id.scrollView2
        }
        // 优先用独立中宫格；其尚未布局（宽高为 0）时回退到盘面容器中心 1/3 区域
        val cell = if (centerId != 0) findViewById<View>(centerId) else null
        val useCell = cell != null && cell.width > 0 && cell.height > 0
        val anchor: View = if (useCell) cell ?: return null else findViewById(containerId) ?: return null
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

    internal fun DivinationActivity.observeRecordGesture(event: android.view.MotionEvent) {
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
    internal fun DivinationActivity.gestureFeedback() {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            }
            if (vib?.hasVibrator() == true) {
                vib.vibrate(VibrationEffect.createOneShot(35, 120))
            }
        } catch (_: Exception) { }
    }
