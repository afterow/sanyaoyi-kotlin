package com.afterow.sanyaoyi.testing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.File

/**
 * 截图落盘的唯一入口：负责「分级」与「压缩」两件事。
 *
 * 分级：-PshotTier=core 时只写核心样张（首页、卦例、八字、九爻/小成图、排盘配置主形态等 20 余张），
 * 日常改动用它，几分钟内能看完；不带该参数（full）时全量写，发版前逐屏验收。
 *
 * 压缩：默认 JPEG 75：明确 UI 的文字与线条肉眼无差，样张体积约为 PNG 的三分之一；
 * 带透明通道的画布先铺白底再压，避免透明区域转黑。
 */
object Shots {
    private const val JPEG_QUALITY = 75

    /** 核心样张：覆盖每条主流程的一屏，日常改动看这些就够 */
    private val CORE: Set<String> = setOf(
        // 主流程
        "03_home", "04_records", "01_record_detail", "39_record_detail_verification", "40_verify_calendar",
        // 八字
        "02_bazi", "05_bazi_detail", "30_bazi_more", "36_ink_share",
        // 学堂
        "23_school", "school_books", "school_detail",
        // 历史上的今天
        "49_history_today", "50_history_today_0101", "51_history_today_empty", "52_history_today_night",
        "56_appearance", "57_appearance_night",
        // 起卦：九爻 / 小成图的方框与圆盘
        "24_divination_jiuyao", "24_divination_jiuyao_wheel",
        "24_divination_xiaocheng", "24_divination_xiaocheng_wheel",
        // 本轮新交互：抚盘释义（方框/圆盘）、长按应验面板
        "paipan_16_peek_box", "paipan_17_peek_wheel", "paipan_18_switch_morph",
        "xct_19_chase", "xct_20_peek", "xct_21_chase_wheel",
        "xct_22_guicang_upper", "xct_23_guicang_done", "xct_24_guicang_wheel",
        "42_verify_quick_sheet",
        // 应验看板 / 卦例卡片 / 卡片导入
        "43_gua_card", "44_verify_board", "45_card_import",
        "46_record_detail_share", "47_verify_board_empty", "48_verify_board_night",
        // 排盘配置
        "paipan_1_chart", "paipan_4_major", "paipan_9_detail_fortune_off",
        "paipan_13_detail_prosperity_on", "paipan_15_config_prosperity_preview",
        // 十二宫中央四卦的卦符形态（演示盘 + 真实排盘）
        "62_paipan_san_glyph", "63_paipan_san_glyph_only",
        "65_paipan_real_glyph", "66_paipan_real_glyph_only",
        // 其它常用件
        "picker_day", "41_datetime_picker_night", "bk_reader", "20_home_dark"
    )

    private val tier: String = System.getProperty("shot.tier") ?: "full"

    /** 该样张在当前分级下是否要落盘 */
    fun accept(name: String): Boolean = tier != "core" || CORE.contains(name)

    /** 写一张样张；返回落盘文件，被分级过滤掉时返回 null */
    fun write(bitmap: Bitmap, name: String): File? {
        if (!accept(name)) return null
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        val file = File(dir, "$name.jpg")
        runCatching {
            val flat = flatten(bitmap)
            file.outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            if (flat !== bitmap) flat.recycle()
            println("saved ${file.absolutePath}")
        }.onFailure { println("截图写入失败：${it.message}") }
        return file
    }

    /** 无损 PNG 落盘，仅供「作为另一个用例输入」的中间图使用 */
    fun writePng(bitmap: Bitmap, name: String): File? {
        if (!accept(name)) return null
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        val file = File(dir, "$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** 带透明通道的位图先铺白底，否则 JPEG 会把透明处压成黑色 */
    private fun flatten(src: Bitmap): Bitmap {
        if (!src.hasAlpha()) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(src, 0f, 0f, null)
        }
        return out
    }
}
