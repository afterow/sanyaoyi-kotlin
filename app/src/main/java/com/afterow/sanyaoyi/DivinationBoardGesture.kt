package com.afterow.sanyaoyi

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.viewpager2.widget.ViewPager2
import com.afterow.sanyaoyi.widgets.PeekOverlay
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 卦盘上的「抚盘」与「换盘」手势：全部在 Activity 顶层观察，不消费事件。
 *
 * 为什么不在盘面上加 OnTouchListener：盘面在 ViewPager2 里，一旦把 DOWN 吃掉，
 * 横向翻页、纵向滚动就都断在这一层了。这里沿用 [observeRecordGesture] 的做法——
 * 只听不接，始终返回 super，原有翻页/滚动/中宫下滑唤记录都不受影响。
 *
 * 由当前页实现 [BoardGestureHost] 提供三件事：盘面矩形、按点命中某一位、方框↔圆盘互换。
 *  - 抚盘：按住 120ms 未移动 → 弹出该位释义卡，抬手或一移动就收起；
 *  - 换盘：双击盘面、双指在盘面上捏合（指距变化超过 44dp）→ 方框九宫 ↔ 圆形洛书盘。
 *
 * 阈值都是经验值，九宫边角格与横向翻页最容易抢事件，真机手感以 [MOVE_SLOP_DP] 与
 * [DOUBLE_TAP_SLOP_DP] 为调节旋钮。
 */

/** 盘面交互宿主：九爻页实现，未来小成图页可复用同一套手势 */
interface BoardGestureHost {
    /** 盘面在屏幕上的矩形 [left, top, right, bottom]；未布局返回 null */
    fun boardRect(): FloatArray?

    /** 屏幕坐标命中某一位 → 显示释义并返回 true */
    fun peekAtScreen(x: Float, y: Float): Boolean

    /** 收起释义（含格位高亮） */
    fun hidePeek()

    /** 方框九宫 ↔ 圆形洛书盘 */
    fun toggleBoardStyle()
}

/** 按住多久弹释义卡：低于此值视为点按，避免滑动时闪一下 */
private const val PEEK_HOLD_MS = 120L

/** 单次点按的最长时长与最大位移，超出即不算「双击的第一下」 */
private const val TAP_MS = 240L

/** 双击间隔与两次落点距离 */
private const val DOUBLE_TAP_MS = 320L
private const val DOUBLE_TAP_SLOP_DP = 44f

/** 按下后位移超过该值即判定为滑动，取消释义 */
private const val MOVE_SLOP_DP = 10f

/** 双指指距变化超过该值即换盘 */
private const val PINCH_SLOP_DP = 44f

private fun densityOf(activity: DivinationActivity): Float =
    activity.resources.displayMetrics.density

/** 当前页的盘面宿主；页面尚未建视图时返回 null */
internal fun DivinationActivity.currentBoardHost(): BoardGestureHost? {
    val vp = findViewById<ViewPager2>(R.id.viewPager) ?: return null
    val adapter = vp.adapter as? ViewPagerAdapter ?: return null
    val fragment = adapter.createFragment(vp.currentItem)
    if (!fragment.isAdded || fragment.view == null) return null
    return fragment as? BoardGestureHost
}

/** 双指指距（第 0、1 根手指），用屏幕坐标，避免子视图缩放影响 */
private fun spanOf(event: MotionEvent): Float =
    hypot(event.getRawX(0) - event.getRawX(1), event.getRawY(0) - event.getRawY(1))

/** 观察盘面手势。只读事件、不改事件，任何情况下都不消费 */
internal fun DivinationActivity.observeBoardGesture(event: MotionEvent) {
    val host = currentBoardHost()
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            cancelBoardGesture()
            if (host == null) return
            val rect = host.boardRect() ?: return
            if (event.rawX < rect[0] || event.rawX > rect[2] ||
                event.rawY < rect[1] || event.rawY > rect[3]
            ) return

            boardTracking = true
            boardMoved = false
            boardPeekShown = false
            boardDownX = event.rawX
            boardDownY = event.rawY
            boardDownTime = event.downTime
            // 按住不动才出释义：滑动手势不该被打断性地闪一张卡
            val pending = Runnable {
                boardPeekRunnable = null
                if (boardTracking && !boardMoved && boardPinchStart <= 0f && host.peekAtScreen(boardDownX, boardDownY)) {
                    boardPeekShown = true
                }
            }
            boardPeekRunnable = pending
            boardHandler.postDelayed(pending, PEEK_HOLD_MS)
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            // 第二根手指落下：先收释义，再记录初始指距，捏合过程中不再触发按压
            dropBoardPeek(host)
            if (boardTracking && event.pointerCount >= 2) {
                boardPinchStart = spanOf(event)
            }
        }

        MotionEvent.ACTION_MOVE -> {
            if (!boardTracking) return
            if (!boardMoved) {
                val moved = hypot(event.rawX - boardDownX, event.rawY - boardDownY)
                if (moved > MOVE_SLOP_DP * densityOf(this)) {
                    boardMoved = true
                    dropBoardPeek(host)
                }
            }
            if (boardPinchStart > 0f && !boardPinchFired && event.pointerCount >= 2) {
                if (abs(spanOf(event) - boardPinchStart) > PINCH_SLOP_DP * densityOf(this)) {
                    boardPinchFired = true
                    host?.toggleBoardStyle()
                }
            }
        }

        MotionEvent.ACTION_UP -> {
            cancelBoardPeekPending()
            if (boardPeekShown) host?.hidePeek()
            val quick = event.eventTime - boardDownTime <= TAP_MS &&
                hypot(event.rawX - boardDownX, event.rawY - boardDownY) <= MOVE_SLOP_DP * densityOf(this)
            if (boardTracking && quick && !boardPinchFired && host != null) {
                val now = SystemClock.uptimeMillis()
                val nearLast = hypot(event.rawX - boardTapX, event.rawY - boardTapY) <=
                    DOUBLE_TAP_SLOP_DP * densityOf(this)
                if (boardTapTime > 0L && now - boardTapTime <= DOUBLE_TAP_MS && nearLast) {
                    boardTapTime = 0L
                    host.toggleBoardStyle()
                } else {
                    boardTapTime = now
                    boardTapX = event.rawX
                    boardTapY = event.rawY
                }
            }
            boardTracking = false
            boardPeekShown = false
            boardPinchStart = 0f
            boardPinchFired = false
        }

        MotionEvent.ACTION_CANCEL -> {
            dropBoardPeek(host)
            boardTracking = false
            boardPinchStart = 0f
            boardPinchFired = false
        }
    }
}

/** 抬手/滑动/多指时统一收尾：撤掉待弹释义、收起已弹的卡 */
private fun DivinationActivity.dropBoardPeek(host: BoardGestureHost?) {
    cancelBoardPeekPending()
    if (boardPeekShown) {
        host?.hidePeek()
        boardPeekShown = false
    }
}

private fun DivinationActivity.cancelBoardPeekPending() {
    boardPeekRunnable?.let { boardHandler.removeCallbacks(it) }
    boardPeekRunnable = null
}

/** 翻页/销毁时收尾：卡不能留在别的页上 */
internal fun DivinationActivity.cancelBoardGesture() {
    cancelBoardPeekPending()
    if (boardPeekShown) {
        currentBoardHost()?.hidePeek()
        boardPeekShown = false
    }
    boardTracking = false
    boardMoved = false
    boardPinchStart = 0f
    boardPinchFired = false
}

/** 手势用到的瞬时状态，挂在 Activity 上，跨事件保持 */
internal object BoardGestureState {
    val handler: Handler by lazy { Handler(Looper.getMainLooper()) }
}

/** 供 [DivinationActivity] 直接用的 Handler */
internal val DivinationActivity.boardHandler: Handler
    get() = BoardGestureState.handler
