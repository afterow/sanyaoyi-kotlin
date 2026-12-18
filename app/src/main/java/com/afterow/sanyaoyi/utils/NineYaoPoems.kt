package com.afterow.sanyaoyi.utils

import android.content.Context
import org.json.JSONObject

/**
 * 三才八阵五百一十二卦解卦诗。
 *
 * 数据源：《三才八阵指迷录补注》下编，按卦号（上/中/下三才先天序拼成，如 735）索引。
 * 诗文以 app 内置原文为准（不裁字数：七言、八言及三言前缀均照原文），
 * app 缺收的卦以书页 OCR 补缺；318 离乾坤、587 巽坤艮 两卦经裁定采用 OCR 七言版。
 * 断语已改为按九爻状态实时推算，readings 字段仅作数据兼容与测试对照。
 * 文案存放于 assets/jiuyao_poems.json，首次访问时懒加载，避免拖慢冷启动。
 */
object NineYaoPoems {

    data class Poem(
        val code: String,          // 三位卦号，如 "735"
        val gua: String,           // 三才卦名，如 "艮离巽"
        val lines: List<String>,   // 诗句（照 app 原文分句，字数不裁）
        val readings: List<String> // 断语，如 "天地:合一诸事易成"
    ) {
        /** 诗文合并为可显示的多行文本 */
        fun poemText(): String = lines.joinToString("\n")

        /** 断语合并为可显示的多行文本 */
        fun readingsText(): String = readings.joinToString("\n")
    }

    @Volatile
    private var map: Map<String, Poem>? = null

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun load(context: Context) {
        if (map != null) return
        try {
            val text = context.assets.open("jiuyao_poems.json")
                .bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val result = LinkedHashMap<String, Poem>()
            root.keys().forEach { key ->
                val o = root.optJSONObject(key) ?: return@forEach
                val linesArr = o.optJSONArray("lines")
                val readingsArr = o.optJSONArray("readings")
                val lines = buildList {
                    if (linesArr != null) {
                        for (i in 0 until linesArr.length()) add(linesArr.optString(i))
                    }
                }
                val readings = buildList {
                    if (readingsArr != null) {
                        for (i in 0 until readingsArr.length()) add(readingsArr.optString(i))
                    }
                }
                result[key] = Poem(
                    code = key,
                    gua = o.optString("gua"),
                    lines = lines,
                    readings = readings
                )
            }
            map = result
        } catch (_: Exception) {
            // assets 缺失或解析失败时保持空，页面会显示「暂缺」
        }
    }

    private fun ensureLoaded() {
        if (map != null) return
        val ctx = appContext ?: return
        synchronized(this) {
            if (map == null) load(ctx)
        }
    }

    /** 按三位卦号取解卦诗，如 poem("735") */
    fun poem(code: String): Poem? {
        ensureLoaded()
        return map?.get(code)
    }

    /** 已加载的卦数，便于调试与测试 */
    fun size(): Int {
        ensureLoaded()
        return map?.size ?: 0
    }
}
