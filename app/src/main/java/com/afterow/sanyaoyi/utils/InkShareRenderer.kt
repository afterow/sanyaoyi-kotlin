package com.afterow.sanyaoyi.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.afterow.sanyaoyi.R
import kotlin.random.Random

/**
 * 「宋代水墨」分享长图渲染器 —— 严格复刻示例图排版。
 *
 * 参照底图尺寸 1024×1792，采用传统竖排三列：
 *   - 中列：大字干支（甲/子/丙/寅/戊/辰/庚/申）
 *   - 左列：柱名（年柱/月柱/日柱/时柱）
 *   - 右列：天干十神（每柱一组两字，竖直排在对应天干旁；不含地支十神）
 * 顶部横排题跋「天行有常，命理存心」，副标题竖排「八字命盘」，
 * 右下两枚朱砂闲章（文字来自用户在「我的-印章配置」中的设置）。
 * 所有干支与十神均来自真实排盘。
 */
object InkShareRenderer {

    /** 一柱的真实排盘数据 */
    data class Pillar(
        val stem: String,       // 天干，如「甲」
        val branch: String,     // 地支，如「子」
        val stemStar: String,   // 天干十神全称，如「七杀」
        val branchStar: String  // 地支十神（保留字段，水墨图不显示）
    )

    private const val W = 1024
    private const val H = 1792

    private val INK = 0xFF2B2622.toInt()       // 浓墨（大字干支 / 题跋）
    private val INK_SOFT = 0xFF40372F.toInt()  // 淡墨（柱名 / 十神 / 副标题）
    private val SEAL = 0xFFAA2E24.toInt()      // 朱砂
    private val PAPER = 0xFFEFE7D6.toInt()     // 宣纸（斑驳镂空用）

    // 各元素纵向中心 y（从示例图逐像素测量）
    private val TITLE_CY = 170f                                   // 题跋
    private val SUB_CYS = floatArrayOf(577f, 627f, 684f, 739f)    // 八字命盘（4字）
    private val GAN_CYS = floatArrayOf(                            // 中列干支（8字）
        830f, 919f, 1025f, 1105f, 1205f, 1295f, 1395f, 1485f
    )
    private val LABEL_CYS = floatArrayOf(                          // 左列柱名（8字）
        823f, 878f, 1017f, 1074f, 1214f, 1266f, 1413f, 1468f
    )
    // 右列天干十神：每柱一组两字，竖直排在对应天干旁（不再显示地支十神）
    private val STAR_CYS = floatArrayOf(
        813f, 849f,        // 年柱天干十神
        1011f, 1049f,      // 月柱
        1208f, 1245f,      // 日柱
        1410f, 1446f       // 时柱
    )

    private const val X_LABEL = 402f   // 左列柱名中心
    private const val X_GAN = 507f     // 中列干支中心
    private const val X_STAR = 600f    // 右列十神中心
    private const val X_SUB = 480f     // 副标题中心

    /**
     * 渲染水墨长图。
     * @param bgRes 兼容旧调用保留（示例图背景固定，内部使用内置水墨底图）
     * @param seal1 第一枚印章文字（默认「清和子」）
     * @param seal2 第二枚印章文字（默认「观命」）
     */
    @Suppress("UNUSED_PARAMETER")
    fun render(
        context: Context,
        pillars: List<Pillar>,
        bgRes: Int = 0,
        seal1: String = "清和子",
        seal2: String = "观命"
    ): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // 1) 固定水墨底图（已擦除示例文字，保留山水与宣纸纹理）
        val bg = BitmapFactoryDecode.decode(context, R.drawable.ink_bg_song)
        if (bg != null) {
            val scale = maxOf(W.toFloat() / bg.width, H.toFloat() / bg.height)
            val m = Matrix().apply {
                setScale(scale, scale)
                postTranslate((W - bg.width * scale) / 2f, (H - bg.height * scale) / 2f)
            }
            canvas.drawBitmap(bg, m, null)
            bg.recycle()
        } else {
            canvas.drawColor(PAPER)
        }

        val brush = brushFont(context)

        // 2) 题跋（横排，居中偏上）
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brush; color = INK; textSize = 70f; textAlign = Paint.Align.CENTER
        }
        drawTextCenterY(canvas, "天行有常，命理存心", 532f, TITLE_CY, titlePaint)

        // 3) 副标题「八字命盘」竖排
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brush; color = INK_SOFT; textSize = 56f; textAlign = Paint.Align.CENTER
        }
        drawChars(canvas, "八字命盘", X_SUB, SUB_CYS, subPaint)

        // 4) 三列主体
        val ganPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brush; color = INK; textSize = 92f; textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brush; color = INK_SOFT; textSize = 52f; textAlign = Paint.Align.CENTER
            textScaleX = 0.88f
        }
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = brush; color = INK_SOFT; textSize = 34f; textAlign = Paint.Align.CENTER
        }
        val labels = listOf("年柱", "月柱", "日柱", "时柱")

        for (i in 0 until minOf(4, pillars.size)) {
            val p = pillars[i]
            // 中列：天干 + 地支
            drawTextCenterY(canvas, p.stem.take(1), X_GAN, GAN_CYS[i * 2], ganPaint)
            drawTextCenterY(canvas, p.branch.take(1), X_GAN, GAN_CYS[i * 2 + 1], ganPaint)
            // 左列：柱名两字
            drawTextCenterY(canvas, labels[i].take(1), X_LABEL, LABEL_CYS[i * 2], labelPaint)
            drawTextCenterY(canvas, labels[i].drop(1).take(1), X_LABEL, LABEL_CYS[i * 2 + 1], labelPaint)
            // 右列：只画天干十神两字，竖直排在对应天干旁
            val s = p.stemStar.take(2)
            for (k in s.indices) {
                val idx = i * 2 + k
                if (idx < STAR_CYS.size) {
                    drawTextCenterY(canvas, s[k].toString(), X_STAR, STAR_CYS[idx], starPaint)
                }
            }
        }

        // 5) 右下朱砂闲章（文字来自配置）
        drawSeal(canvas, seal1, 866f, 1460f, 79f, 151f, brush, 1)
        drawSeal(canvas, seal2, 871f, 1643f, 56f, 74f, brush, 2)

        return bmp
    }

    /** 复用的字高度量对象 */
    private val metrics = android.graphics.Paint.FontMetrics()

    /** 在给定「视觉中心 y」绘制字符（把 baseline 换算到字体包围盒中心） */
    private fun drawTextCenterY(canvas: Canvas, text: String, cx: Float, centerY: Float, paint: Paint) {
        paint.getFontMetrics(metrics)
        val baseline = centerY - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
    }

    private fun drawChars(canvas: Canvas, text: String, cx: Float, cys: FloatArray, paint: Paint) {
        for (i in text.indices) {
            if (i < cys.size) drawTextCenterY(canvas, text[i].toString(), cx, cys[i], paint)
        }
    }

    /**
     * 绘制斑驳篆刻质感的朱砂印章：红底 → 白字 → 随机镂空斑点（露出宣纸底）。
     * 用固定 seed 保证同一印章每次渲染斑点一致、可复现。
     */
    private fun drawSeal(
        canvas: Canvas, text: String, x: Float, y: Float, w: Float, h: Float,
        brush: Typeface, seed: Int
    ) {
        val safe = text.take(4).ifBlank { "印" }
        val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SEAL }
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), 6f, 6f, box)

        val n = safe.length
        val step = h / (n + 0.35f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; typeface = brush; textAlign = Paint.Align.CENTER
            textSize = minOf(w * 0.92f, h / n * 0.86f); textScaleX = 0.92f
        }
        for (i in safe.indices) {
            val cy = y + h / 2f + (i - (n - 1) / 2f) * step
            drawTextCenterY(canvas, safe[i].toString(), x + w / 2f, cy, textPaint)
        }

        // 斑驳：用宣纸色的小点随机镂空红底与白字，模拟金石篆刻的残缺质感
        val rng = Random(seed * 7919 + 13)
        val chip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PAPER; alpha = 210 }
        val count = (w * h / 90).toInt().coerceIn(40, 260)
        repeat(count) {
            val px = x + rng.nextFloat() * w
            val py = y + rng.nextFloat() * h
            val r = 0.8f + rng.nextFloat() * 2.1f
            canvas.drawCircle(px, py, r, chip)
        }
        // 边缘轻微残缺
        repeat(14) {
            val onTop = rng.nextBoolean()
            val px = x + rng.nextFloat() * w
            val py = if (onTop) y + rng.nextFloat() * 3f else y + h - rng.nextFloat() * 3f
            canvas.drawCircle(px, py, 1.2f + rng.nextFloat() * 2f, chip)
        }
    }

    /** 字体只在首次渲染时解析，之后复用；资源字体解析一次约几十毫秒 */
    private var cachedBrush: Typeface? = null

    private fun brushFont(context: Context): Typeface = cachedBrush ?: (
        runCatching { ResourcesCompat.getFont(context, R.font.mashan_zheng) }.getOrNull()
            ?: runCatching { ResourcesCompat.getFont(context, R.font.song_myung) }.getOrNull()
            ?: Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        ).also { cachedBrush = it }

    /** 背景图解码封装（便于测试替换） */
    internal object BitmapFactoryDecode {
        fun decode(context: Context, res: Int): Bitmap? =
            android.graphics.BitmapFactory.decodeResource(context.resources, res)
    }
}
