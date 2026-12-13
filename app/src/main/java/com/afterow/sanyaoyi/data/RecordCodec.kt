package com.afterow.sanyaoyi.data

import org.json.JSONArray

/**
 * 卦例列表字段的结构化编解码。
 *
 * 旧格式用逗号/竖线拼接，理论上字段含分隔符会损坏（虽然当前数据受控不含分隔符）。
 * 新格式用 JSON 数组，自动转义，彻底消除分隔符风险；读取时兼容旧格式，
 * 因此无需数据库 migration（列仍为 TEXT）。
 */
object RecordCodec {

    fun encodeInts(values: List<Int>): String = JSONArray(values).toString()

    /** 解析 JSON 数组；若不是 JSON（旧数据），回退逗号分隔解析 */
    fun decodeInts(raw: String): List<Int> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            return runCatching {
                val arr = JSONArray(trimmed)
                (0 until arr.length()).map { arr.getInt(it) }
            }.getOrDefault(emptyList())
        }
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    fun encodeStrings(values: List<String>): String = JSONArray(values).toString()

    /** 解析 JSON 数组；若不是 JSON（旧数据），回退竖线分隔解析 */
    fun decodeStrings(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            return runCatching {
                val arr = JSONArray(trimmed)
                (0 until arr.length()).map { arr.getString(it) }
            }.getOrDefault(emptyList())
        }
        return raw.split("|").filter { it.isNotEmpty() }
    }
}
