package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.afterow.sanyaoyi.data.QrCode
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.utils.YaoFlip
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 卦例卡片：把一卦画成可分享的竖版图，右下角带可复现该卦的二维码。
 *
 * 与命盘长图（[BaziShareRenderer]）不同，这里不是截屏，而是**重新绘制**：
 * 卡片固定 900×1680、固定纸墨配色，不受当前主题、字号、屏幕宽度影响，
 * 因此同一卦在任何手机上分享出来都是同一张图，也便于做像素级回归。
 *
 * 画布坐标全部用固定像素：位图尺寸固定，密度缩放在这里没有意义。
 */
internal object GuaCardRenderer {

    const val WIDTH = 900
    const val HEIGHT = 1680

    // 纸墨固定色：分享图不跟随六套主题，避免「同一卦换主题后分享图也不一样」
    private const val PAPER = 0xFFFCFBF8.toInt()
    private const val CARD = 0xFFFFFFFF.toInt()
    private const val INK = 0xFF1D1D1F.toInt()
    private const val INK2 = 0xFF5B5750.toInt()
    private const val INK3 = 0xFF8C99A3.toInt()
    private const val EDGE = 0xFFE7E4DB.toInt()
    private const val RED = 0xFFB23A34.toInt()
    private const val GREEN = 0xFF2E7D32.toInt()
    private const val ORANGE = 0xFFB26A00.toInt()

    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /** 卡片的全部输入：渲染器只读这些字段，不访问数据库 */
    data class Source(
        val dateTime: LocalDateTime,
        val lines: List<Int>,
        val changing: List<Int>,
        val manGua: String,
        val bianGua: String,
        val huGua: String,
        val question: String,
        val verification: String,
        val sourceLabel: String,
        val qrText: String
    )

    fun render(source: Source): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PAPER)

        // 纸面：一张带细边的卡纸，四周留白
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = CARD
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = EDGE
        }
        val cardRect = RectF(36f, 36f, WIDTH - 36f, HEIGHT - 36f)
        canvas.drawRoundRect(cardRect, 28f, 28f, card)
        canvas.drawRoundRect(cardRect, 28f, 28f, border)

        drawHeader(canvas, source)
        drawPillars(canvas, source.dateTime)
        drawDivider(canvas, 372f)
        drawGua(canvas, source)
        drawStamp(canvas, source.verification)
        drawQuestion(canvas, source.question)
        drawQr(canvas, source.qrText)

        return bitmap
    }

    // ---------------- 顶部 ----------------

    private fun drawHeader(canvas: Canvas, source: Source) {
        // 朱印式小方块：墨底白字
        val seal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = INK
        }
        canvas.drawRoundRect(RectF(64f, 92f, 136f, 164f), 10f, 10f, seal)
        val sealText = textPaint(44f, 0xFFFFFFFF.toInt(), bold = true, serif = true)
        drawCentered(canvas, "爻", 100f, 146f, sealText)

        canvas.drawText("卦例卡片", 160f, 148f, textPaint(46f, INK, bold = true, serif = true))
        val right = textPaint(26f, INK3)
        val label = source.sourceLabel
        canvas.drawText(label, WIDTH - 64f - right.measureText(label), 146f, right)

        canvas.drawText(
            source.dateTime.format(dateFormat), 64f, 234f,
            textPaint(36f, INK2)
        )
    }

    /** 四柱：与详情页一致，取自起卦时间的真太阳历四柱 */
    private fun drawPillars(canvas: Canvas, time: LocalDateTime) {
        val text = runCatching {
            val solar = SolarTime.fromYmdHms(
                time.year, time.monthValue, time.dayOfMonth,
                time.hour, time.minute, time.second
            )
            val ec = solar.lunarHour.eightChar
            "四柱  ${ec.year} ${ec.month} ${ec.day} ${ec.hour}"
        }.getOrDefault("")
        if (text.isNotBlank()) canvas.drawText(text, 64f, 300f, textPaint(30f, INK3))
    }

    private fun drawDivider(canvas: Canvas, y: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = EDGE
            strokeWidth = 2f
        }
        canvas.drawLine(64f, y, WIDTH - 64f, y, paint)
    }

    // ---------------- 卦象 ----------------

    private fun drawGua(canvas: Canvas, source: Source) {
        val benBits = source.lines.map { if (it % 2 == 0) 0 else 1 }
        // lines 是 3 个起卦数，奇偶成爻；变卦按动爻取反，与排盘页同一套规则
        val bianBits = YaoFlip.bian(benBits, *source.changing.toIntArray())

        drawTrigram(canvas, benBits, source.changing, 260f)
        drawTrigram(canvas, bianBits, emptyList(), 640f)

        val namePaint = textPaint(42f, INK, bold = true, serif = true)
        drawCentered(canvas, source.manGua, 260f, 786f, namePaint)
        drawCentered(canvas, source.bianGua, 640f, 786f, namePaint)
        drawCentered(canvas, "之", 450f, 700f, textPaint(34f, INK3, serif = true))

        if (source.huGua.isNotBlank()) {
            drawCentered(canvas, "互卦 ${source.huGua}", 450f, 842f, textPaint(28f, INK3))
        }
    }

    /** 三爻：下→上绘制，动爻标朱点 */
    private fun drawTrigram(canvas: Canvas, bits: List<Int>, moving: List<Int>, centerX: Float) {
        val barWidth = 260f
        val barHeight = 20f
        val gap = 66f
        val bottomY = 660f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RED }

        for (i in 0..2) {
            val y = bottomY - i * gap
            val left = centerX - barWidth / 2
            if (i < bits.size && bits[i] == 1) {
                canvas.drawRoundRect(RectF(left, y - barHeight / 2, left + barWidth, y + barHeight / 2), 6f, 6f, line)
            } else {
                val seg = (barWidth - 44f) / 2
                canvas.drawRoundRect(RectF(left, y - barHeight / 2, left + seg, y + barHeight / 2), 6f, 6f, line)
                canvas.drawRoundRect(
                    RectF(left + seg + 44f, y - barHeight / 2, left + barWidth, y + barHeight / 2), 6f, 6f, line
                )
            }
            if (i in moving) {
                canvas.drawCircle(left + barWidth + 26f, y, 11f, dot)
            }
        }
    }

    // ---------------- 应验与问题 ----------------

    private fun drawStamp(canvas: Canvas, verification: String) {
        val (text, color) = when (verification) {
            Verification.YES -> "应验" to GREEN
            Verification.PART -> "部分应验" to ORANGE
            Verification.NO -> "未应验" to RED
            else -> "待验证" to INK3
        }
        val rect = RectF(64f, 900f, 64f + 56f + text.length * 34f, 972f)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            this.color = color
        }
        canvas.drawRoundRect(rect, 14f, 14f, stroke)
        drawCentered(canvas, text, rect.centerX(), 950f, textPaint(32f, color, bold = true))
    }

    private fun drawQuestion(canvas: Canvas, question: String) {
        val label = textPaint(26f, INK3)
        canvas.drawText("所问", 64f, 1036f, label)
        if (question.isBlank()) {
            canvas.drawText("（未记录所问之事）", 150f, 1036f, textPaint(32f, INK3))
            return
        }
        val body = textPaint(32f, INK)
        var line = ""
        var y = 1036f
        var used = 0
        for (ch in question) {
            val candidate = line + ch
            if (body.measureText(candidate) > WIDTH - 150f - 64f) {
                canvas.drawText(line, 150f, y, body)
                used++
                if (used >= 2) {
                    // 只留两行：超出部分省略，卡片不承担全文展示
                    canvas.drawText("…", WIDTH - 64f - body.measureText("…"), y, body)
                    return
                }
                line = ch.toString()
                y += 46f
            } else {
                line = candidate
            }
        }
        if (line.isNotEmpty()) canvas.drawText(line, 150f, y, body)
    }

    // ---------------- 二维码 ----------------

    private fun drawQr(canvas: Canvas, qrText: String) {
        val sheet = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = CARD
        }
        val sheetBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = EDGE
        }
        val rect = RectF(200f, 1090f, WIDTH - 200f, 1590f)
        canvas.drawRoundRect(rect, 20f, 20f, sheet)
        canvas.drawRoundRect(rect, 20f, 20f, sheetBorder)

        val qr = runCatching { QrCode.encode(qrText, 400) }.getOrNull()
        if (qr != null) {
            // 按实际像素居中：模块数不能整除时出图比 400 略大，靠左对齐会看着偏
            canvas.drawBitmap(
                qr,
                rect.centerX() - qr.width / 2f,
                rect.centerY() - qr.height / 2f,
                null
            )
        } else {
            drawCentered(canvas, "二维码生成失败", rect.centerX(), rect.centerY(), textPaint(30f, RED))
        }
        drawCentered(
            canvas, "扫码复现这一卦 · 三爻", 450f, 1626f,
            textPaint(26f, INK3)
        )
    }

    // ---------------- 绘字工具 ----------------

    private fun textPaint(
        size: Float,
        color: Int,
        bold: Boolean = false,
        serif: Boolean = false
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(
            if (serif) Typeface.SERIF else Typeface.DEFAULT,
            if (bold) Typeface.BOLD else Typeface.NORMAL
        )
    }

    private fun drawCentered(canvas: Canvas, text: String, centerX: Float, baseline: Float, paint: Paint) {
        canvas.drawText(text, centerX - paint.measureText(text) / 2f, baseline, paint)
    }
}
