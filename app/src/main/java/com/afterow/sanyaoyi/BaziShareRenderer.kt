package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader.TileMode
import android.graphics.Typeface
import android.text.TextPaint
import android.view.View
import android.widget.Toast
import com.afterow.sanyaoyi.utils.StartupTrace
import com.tyme.enums.Gender
import java.io.File

/**
 * 命盘分享长图：把当前页命盘画成图，顶部加一条摘要（四柱、造别、旺衰），
 * 再交给内置预览页决定保存或系统分享。
 *
 * 从 BaziActivity 拆出，宿主只调 [share]。
 */
internal class BaziShareRenderer(private val host: BaziActivity) {

    /** 生成当前页长图并进入预览页；页面尺寸未知时直接返回 */
    fun share() {
        val content = host.binding.chartContent
        if (content.width <= 0 || content.height <= 0) return
        // 只截到最后一个子视图底部，避免 fillViewport 造成的空白
        var lastBottom = 0
        for (index in 0 until content.childCount) {
            val child = content.getChildAt(index)
            if (child.visibility == View.VISIBLE) lastBottom = maxOf(lastBottom, child.bottom)
        }
        if (lastBottom <= 0) lastBottom = content.height
        val captureHeight = (lastBottom + 12 * host.resources.displayMetrics.density)
            .toInt().coerceAtMost(content.height).coerceAtLeast(1)
        val density = host.resources.displayMetrics.density
        val headerHeight = (84 * density).toInt()
        val bitmap = Bitmap.createBitmap(
            content.width, captureHeight + headerHeight,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(host.baziSep())
        drawShareHeader(canvas, content.width, headerHeight, density)
        canvas.save()
        canvas.translate(0f, headerHeight.toFloat())
        // 分享出去的是静态长图：绘制时临时隐藏开关/按钮等交互控件的外观，
        // 否则系统图片编辑器打开时会看到"看起来能点其实点不动"的假控件。
        // 用 INVISIBLE 保留占位，绘制后立即恢复，不影响屏幕上的真实页面。
        val chromeViews = listOfNotNull(
            host.binding.fetalToggle, host.binding.instantButton,
            host.binding.taijiBar, host.binding.todayButton
        )
        val originalVisibility = chromeViews.map { it.visibility }
        chromeViews.forEach { it.visibility = View.INVISIBLE }
        try {
            content.draw(canvas)
        } finally {
            chromeViews.forEachIndexed { i, v -> v.visibility = originalVisibility[i] }
        }
        canvas.restore()
        // 每次用新文件名，避免系统图片编辑器/查看器缓存到上一次的旧图
        val file = File(host.cacheDir, "bazi_chart_${System.currentTimeMillis()}.png")
        runCatching {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // 组装水墨风格所需的真实排盘数据：每柱「干|支|天干十神|地支本气十神」
            val dayStem = host.baseStem
            val pillarData = listOf(host.eightChar.year, host.eightChar.month, host.eightChar.day, host.eightChar.hour)
                .joinToString(";") { p ->
                    val stemStar = dayStem.getTenStar(p.heavenStem).name
                    val branchStar = p.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                        ?.let { dayStem.getTenStar(it).name } ?: ""
                    "${p.heavenStem.name}|${p.earthBranch.name}|$stemStar|$branchStar"
                }
            val termName = runCatching { host.vm.birthTermName() }.getOrDefault("立春")
            // 先进入内置预览页：用户看清长图后再决定保存相册或系统分享，
            // 返回可直接回八字页，不会卡在系统的孤立图片编辑器里。
            host.startActivity(BaziSharePreviewActivity.createIntent(host, file.absolutePath, pillarData, termName))
        }.onFailure {
            Toast.makeText(host, "生成图片失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun drawShareHeader(
        canvas: Canvas,
        width: Int,
        height: Int,
        density: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fillHeaderBackground(canvas, width, height, paint)

        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.c(R.color.c_ffffff)
            textSize = 21 * density
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
        }
        canvas.drawText("八字命盘", 20 * density, 33 * density, title)

        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.c(R.color.c_d9c79a)
            textSize = 12.5f * density
        }
        val pillars = listOf(
            host.eightChar.year.name, host.eightChar.month.name,
            host.eightChar.day.name, host.eightChar.hour.name
        ).joinToString("  ")
        canvas.drawText(pillars, 20 * density, 55 * density, sub)

        val meta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.c(R.color.c_a8bbb0)
            textSize = 11f * density
        }
        val zao = if (host.gender == Gender.MAN) "乾造" else "坤造"
        val elementText = host.binding.elementText.text?.toString()?.replace("\n", " ")?.trim().orEmpty()
        val line = if (elementText.isEmpty()) {
            "$zao · ${host.birthTime.year}-${host.birthTime.monthValue}-${host.birthTime.dayOfMonth}"
        } else {
            "$zao · 五行 $elementText"
        }
        canvas.drawText(line, 20 * density, 73 * density, meta)
    }

    private fun fillHeaderBackground(
        canvas: Canvas,
        width: Int,
        height: Int,
        paint: Paint
    ) {
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(AppColors.c(R.color.c_2e3b33), AppColors.c(R.color.c_3f5147)),
            null, TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    private fun dp(v: Int): Int = (v * host.resources.displayMetrics.density).toInt()
}
