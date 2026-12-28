package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.GuaCardCodec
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
import java.time.LocalDateTime

/**
 * 本轮两个新功能的样张：应验看板、卡片导入、卦例卡片本身。
 *
 * 卡片是自绘位图（不经 View 树），所以单独渲染再落盘；两张页面走 Activity 截图。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class GuaCardShotsTest {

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

    /** 造一批有分布的卦例：来源、时辰、本卦、应验状态都不同，看板才有可比的东西 */
    private fun sampleRecords(): List<DivinationRecord> {
        data class Row(val source: String, val time: String, val gua: String, val verify: String)

        val rows = listOf(
            Row(RecordSource.TIME, "2026-11-03T09:20:00", "乾为天", Verification.YES),
            Row(RecordSource.TIME, "2026-11-08T23:40:00", "坤为地", Verification.PART),
            Row(RecordSource.TIME, "2026-11-19T14:05:00", "乾为天", Verification.YES),
            Row(RecordSource.TIME, "2026-12-02T08:30:00", "水雷屯", Verification.NO),
            Row(RecordSource.RANDOM, "2026-11-21T21:10:00", "乾为天", Verification.YES),
            Row(RecordSource.RANDOM, "2026-12-05T16:40:00", "水雷屯", Verification.PENDING),
            Row(RecordSource.COUNTING, "2026-12-09T11:00:00", "坤为地", Verification.PART),
            Row(RecordSource.MANUAL, "2026-12-11T19:30:00", "坤为地", Verification.YES),
            Row(RecordSource.MANUAL, "2026-12-12T12:27:00", "水雷屯", Verification.NO),
            Row(RecordSource.RECORD, "2026-12-14T10:15:00", "乾为天", Verification.YES)
        )
        return rows.mapIndexed { index, row ->
            DivinationRecord(
                id = index + 1L,
                createdAt = index + 1L,
                source = row.source,
                dateTime = row.time,
                lines = "[2,7,5]",
                changingLines = "[1]",
                chart = "[]",
                manGua = row.gua,
                bianGua = row.gua,
                verification = row.verify
            )
        }
    }

    @Test
    fun 应验看板截图() {
        val activity = Robolectric.buildActivity(VerificationBoardActivity::class.java).setup().get()
        activity.render(sampleRecords())
        shot(activity.window.decorView, "44_verify_board")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun 应验看板夜间截图() {
        val activity = Robolectric.buildActivity(VerificationBoardActivity::class.java).setup().get()
        activity.render(sampleRecords())
        shot(activity.window.decorView, "48_verify_board_night")
    }

    @Test
    fun 应验看板空态截图() {
        val activity = Robolectric.buildActivity(VerificationBoardActivity::class.java).setup().get()
        activity.render(emptyList())
        shot(activity.window.decorView, "47_verify_board_empty")
    }

    @Test
    fun 卡片导入页截图() {
        val activity = Robolectric.buildActivity(CardImportActivity::class.java).setup().get()
        shot(activity.window.decorView, "45_card_import")
    }

    @Test
    fun 卦例卡片样张() {
        val card = GuaCardCodec.GuaCard(
            dateTime = LocalDateTime.of(2026, 12, 12, 12, 27, 0),
            lines = listOf(2, 7, 5),
            changing = listOf(1),
            source = RecordSource.TIME,
            verification = Verification.PART,
            verifyDate = "2026-12-20",
            question = "这次合作能谈成吗"
        )
        val qrText = GuaCardCodec.encode(card)
        val bitmap = GuaCardRenderer.render(
            GuaCardRenderer.Source(
                dateTime = card.dateTime,
                lines = card.lines,
                changing = card.changing,
                manGua = "水雷屯",
                bianGua = "水泽节",
                huGua = "山地剥",
                question = card.question,
                verification = card.verification,
                sourceLabel = RecordSource.label(card.source),
                qrText = qrText
            )
        )
        org.junit.Assert.assertEquals(GuaCardRenderer.WIDTH, bitmap.width)
        org.junit.Assert.assertEquals(GuaCardRenderer.HEIGHT, bitmap.height)
        Shots.write(bitmap, "43_gua_card")
    }

    @Test
    fun 卦例详情分享入口截图() {
        val intent = RecordDetailActivity.createNewIntent(
            ApplicationProvider.getApplicationContext(),
            listOf(2, 7, 5),
            listOf(1),
            LocalDateTime.of(2026, 12, 12, 12, 27),
            RecordSource.TIME
        )
        val activity = Robolectric.buildActivity(RecordDetailActivity::class.java, intent).setup().get()
        activity.findViewById<android.widget.EditText>(R.id.questionInput)
            .setText("这次合作能谈成吗")
        shot(activity.window.decorView, "46_record_detail_share")
    }
}
