package com.afterow.sanyaoyi.data

import android.content.Context
import org.json.JSONObject

/**
 * 「历史上的今天」内置事件库。
 *
 * 数据来自维基百科词条整理（开源数据集，见 assets 说明），按「MM-DD」预切成全年 364 天，
 * 每天留中国、世界各若干条、以年份倒序；运行时只读一次并缓存在内存里。
 *
 * 这里只做「取出某天有哪些条」这件纯逻辑的事，排版交给 HistoryTodayActivity。
 */
data class HistoryEvent(val year: Int, val text: String, val china: Boolean)

/** 某一天的全部条目：中国相关在前，世界条目在后，各自按年份倒序 */
data class HistoryDay(val month: Int, val day: Int, val events: List<HistoryEvent>) {

    val china: List<HistoryEvent> get() = events.filter { it.china }

    val world: List<HistoryEvent> get() = events.filterNot { it.china }

    val isEmpty: Boolean get() = events.isEmpty()
}

object HistoryToday {

    /** 未压缩 JSON：aapt 打进 APK 时会自行 deflate，无需自己先压 */
    const val ASSET = "history_today.json"

    /** 366 天内最多 366 个键，缓存一次足够 */
    @Volatile
    private var cache: Map<String, HistoryDay>? = null

    private val lock = Any()

    fun key(month: Int, day: Int): String = "%02d-%02d".format(month, day)

    /** 取某天的条目；没有收录时返回空 [HistoryDay]，界面按空态处理 */
    fun of(context: Context, month: Int, day: Int): HistoryDay =
        load(context)[key(month, day)] ?: HistoryDay(month, day, emptyList())

    fun load(context: Context): Map<String, HistoryDay> {
        cache?.let { return it }
        synchronized(lock) {
            cache?.let { return it }
            // 读取/解析失败时不写缓存：下次进来还会重试，不会被一次异常永久钉成空表
            val parsed = runCatching { parse(readAsset(context)) }.getOrNull()
            if (!parsed.isNullOrEmpty()) cache = parsed
            return parsed ?: emptyMap()
        }
    }

    /** 读紧凑 JSON 原文，交给 [parse] */
    internal fun readAsset(context: Context): String =
        context.assets.open(ASSET).use { raw -> raw.readBytes().toString(Charsets.UTF_8) }

    /**
     * 解析紧凑 JSON：`{"12-28":[{"y":1929,"t":"…","c":1}, …]}`。
     * 脏条目（年份非正、正文为空）直接丢弃，坏键跳过而不影响其他日期。
     */
    internal fun parse(json: String): Map<String, HistoryDay> {
        if (json.isBlank()) return emptyMap()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, HistoryDay>()
        for (key in root.keys()) {
            val parts = key.split("-")
            if (parts.size != 2) continue
            val month = parts[0].toIntOrNull() ?: continue
            val day = parts[1].toIntOrNull() ?: continue
            if (month !in 1..12 || day !in 1..31) continue
            val array = root.optJSONArray(key) ?: continue
            val events = ArrayList<HistoryEvent>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val year = item.optInt("y", 0)
                val text = item.optString("t", "").trim()
                if (year <= 0 || text.isEmpty()) continue
                events.add(HistoryEvent(year = year, text = text, china = item.optInt("c", 0) == 1))
            }
            if (events.isNotEmpty()) {
                out[key] = HistoryDay(month, day, events.sortedByDescending { it.year })
            }
        }
        return out
    }
}
