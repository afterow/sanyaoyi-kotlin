package com.afterow.sanyaoyi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * 二维码生成与识图。
 *
 * 这条链路的失败方式是「静默的」：生成的码太密、缩放算法把像素磨圆、容错等级不够，
 * 都不会报错，只是在对方手机上扫不出来。所以除了往返，还要盯位图尺寸与真实载荷。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QrCodeTest {

    private val card = GuaCardCodec.GuaCard(
        dateTime = LocalDateTime.of(2026, 12, 12, 12, 27, 0),
        lines = listOf(2, 7, 5),
        changing = listOf(1),
        source = RecordSource.TIME,
        verification = Verification.YES,
        verifyDate = "2026-12-20",
        question = "这次合作能谈成吗"
    )

    @Test
    fun `短文本编码后可被识别`() {
        val bitmap = QrCode.encode("hello 三爻", 300)
        assertEquals("hi 文字应能往返", "hello 三爻", QrCode.decode(bitmap))
    }

    @Test
    fun `完整卦例载荷编码后可被识别`() {
        val text = GuaCardCodec.encode(card)
        val bitmap = QrCode.encode(text, 400)
        val scanned = QrCode.decode(bitmap)
        assertEquals("扫出来的文本应与写入一致", text, scanned)
        assertTrue("扫出来还能解成同一卦", GuaCardCodec.decode(scanned)!!.lines == card.lines)
    }

    @Test
    fun `位图尺寸不小于请求边长`() {
        val bitmap = QrCode.encode("size", 200)
        assertTrue("宽 ${bitmap.width} 应 ≥ 200", bitmap.width >= 200)
        assertEquals("二维码应为正方形", bitmap.width, bitmap.height)
    }

    @Test
    fun `矩阵模块数随内容增长但不为负`() {
        val small = QrCode.matrix("a")
        val big = QrCode.matrix(GuaCardCodec.encode(card))
        assertTrue("版本更高、模块更多", big.width >= small.width)
        assertTrue(small.width > 0)
    }

    @Test
    fun `空白位图识别不出内容`() {
        val blank = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
        blank.eraseColor(android.graphics.Color.WHITE)
        assertNull("纯白图不应识别出二维码", QrCode.decode(blank))
    }

    @Test
    fun `零尺寸位图不抛异常`() {
        val tiny = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        assertNull(QrCode.decode(tiny))
    }

    @Test
    fun `截图后再识别仍然稳定`() {
        // 模拟「分享出去被压缩、再截图」的常见链路：缩放一次再扫
        val bitmap = QrCode.encode(GuaCardCodec.encode(card), 400)
        val scaled = android.graphics.Bitmap.createScaledBitmap(
            bitmap, bitmap.width * 2, bitmap.height * 2, false
        )
        assertEquals(
            "放大两倍后仍应识别成功",
            GuaCardCodec.encode(card),
            QrCode.decode(scaled)
        )
    }
}
