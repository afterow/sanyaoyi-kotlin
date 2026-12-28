package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.testing.ScreenshotTest
import com.afterow.sanyaoyi.testing.Shots
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * 「历史上的今天」样张：默认的一天、跨年翻日、没有收录的空日、夜间主题。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class HistoryTodayShotsTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private fun shot(view: View, name: String) {
        if (!Shots.accept(name)) return
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, widthPx, heightPx)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        Shots.write(bmp, name)
    }

    /** 两条往年同日的卦例，用来点亮「往年今日」这张卡 */
    private fun sampleRecords(): List<DivinationRecord> = listOf(
        DivinationRecord(
            id = 1L, createdAt = 1L, source = RecordSource.TIME, dateTime = "2023-12-28T09:20:00",
            lines = "[2,7,5]", changingLines = "[1]", chart = "[]", manGua = "水雷屯", bianGua = "水泽节",
            question = "这次合作能谈成吗", verification = Verification.YES
        ),
        DivinationRecord(
            id = 2L, createdAt = 2L, source = RecordSource.COUNTING, dateTime = "2021-12-28T21:10:00",
            lines = "[1,1,1]", changingLines = "[]", chart = "[]", manGua = "乾为天", bianGua = "乾为天",
            verification = Verification.PART
        )
    )

    private fun open(): HistoryTodayActivity {
        val activity = Robolectric.buildActivity(HistoryTodayActivity::class.java).setup().get()
        activity.records = sampleRecords()
        return activity
    }

    @Test
    fun 今日页截图() {
        val activity = open()
        activity.cursor = LocalDate.of(2026, 12, 28)
        activity.render()
        shot(activity.window.decorView, "49_history_today")
    }

    @Test
    fun 跨年翻日截图() {
        val activity = open()
        activity.cursor = LocalDate.of(2026, 12, 31)
        activity.shift(1)
        shot(activity.window.decorView, "50_history_today_0101")
    }

    @Test
    fun 空日截图() {
        val activity = open()
        activity.cursor = LocalDate.of(2026, 6, 6)
        activity.render()
        shot(activity.window.decorView, "51_history_today_empty")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun 夜间截图() {
        val activity = open()
        activity.cursor = LocalDate.of(2026, 12, 28)
        activity.render()
        shot(activity.window.decorView, "52_history_today_night")
    }
}
