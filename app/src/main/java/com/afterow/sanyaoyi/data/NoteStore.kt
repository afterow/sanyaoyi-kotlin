package com.afterow.sanyaoyi.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import java.time.LocalDateTime
import androidx.core.content.edit

/**
 * 断事笔记存储：每条笔记挂在一次排盘（出生时间）下面，
 * 另外维护一份「排盘时间索引」，供「我的笔记」跨盘罗列。
 */
object NoteStore {

    private const val PREF = "bazi"
    private const val PREFIX = "note_"
    private const val INDEX = "note_charts"
    private const val SEP = '\u0001'

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /** 笔记按分钟对齐，避免同一分钟反复进入产生多个空壳 */
    fun normalize(time: LocalDateTime): LocalDateTime = time.withSecond(0).withNano(0)

    fun key(time: LocalDateTime): String = PREFIX + normalize(time).toString()

    /** 一条笔记编码为 JSON 数组 [label, content]，自动转义，彻底消除分隔符风险 */
    private fun encode(label: String, content: String): String =
        JSONArray().put(label).put(content).toString()

    /** 兼容两种格式：新 JSON 数组；旧「label + SEP + Base64(content)」 */
    private fun decode(line: String): Pair<String, String>? {
        val trimmed = line.trim()
        if (trimmed.startsWith("[")) {
            return runCatching {
                val arr = JSONArray(trimmed)
                arr.getString(0) to arr.getString(1)
            }.getOrNull()
        }
        val parts = line.split(SEP, limit = 2)
        if (parts.size < 2) return null
        val content = runCatching {
            String(Base64.decode(parts[1], Base64.NO_WRAP))
        }.getOrNull() ?: return null
        return parts[0] to content
    }

    fun entries(prefs: SharedPreferences, time: LocalDateTime): MutableList<Pair<String, String>> {
        val raw = prefs.getString(key(time), "") ?: ""
        return raw.split("\n").filter { it.isNotBlank() }.mapNotNull { decode(it) }.toMutableList()
    }

    fun write(prefs: SharedPreferences, time: LocalDateTime, entries: List<Pair<String, String>>) {
        val editor = prefs.edit()
        if (entries.isEmpty()) {
            editor.remove(key(time))
        } else {
            // JSON 每行一条，换行符在 JSON 字符串内被转义为 \\n，不会破坏分行
            val raw = entries.joinToString("\n") { (label, content) -> encode(label, content) }
            editor.putString(key(time), raw)
        }
        editor.apply()
        syncIndex(prefs, time, entries.isNotEmpty())
    }

    /** 记录哪些排盘时间有笔记，新时间排在最前 */
    private fun syncIndex(prefs: SharedPreferences, time: LocalDateTime, hasNote: Boolean) {
        val stamp = normalize(time).toString()
        val list = prefs.getString(INDEX, "")?.split("\n")?.filter { it.isNotBlank() }
            ?.toMutableList() ?: mutableListOf()
        list.removeAll { it.substringBefore(SEP) == stamp }
        if (hasNote) list.add(0, "$stamp${SEP}${stamp}")
        prefs.edit {
            putString(INDEX, list.joinToString("\n"))
        }
    }

    /** 笔记内容是否有变化：编辑出生时间时用来判断要不要跟着搬家 */
    fun hasNotes(prefs: SharedPreferences, time: LocalDateTime): Boolean =
        entries(prefs, time).isNotEmpty()

    /** 整体搬家：编辑出生时间后，原案例的笔记跟到新时间，仍算同一条案例 */
    fun move(prefs: SharedPreferences, from: LocalDateTime, to: LocalDateTime) {
        if (normalize(from) == normalize(to)) return
        val source = entries(prefs, from)
        if (source.isEmpty()) return
        val target = entries(prefs, to)
        write(prefs, to, source + target)
        write(prefs, from, emptyList())
    }

    /** 全部笔记条数 */
    fun totalCount(prefs: SharedPreferences): Int =
        charts(prefs).sumOf { entries(prefs, it).size }

    /** 全部有笔记的排盘时间，最近的在前 */
    fun charts(prefs: SharedPreferences): List<LocalDateTime> =
        prefs.getString(INDEX, "")?.split("\n")
            ?.mapNotNull { line ->
                val stamp = line.substringBefore(SEP).trim()
                runCatching { LocalDateTime.parse(stamp) }.getOrNull()
            }
            ?.distinct()
            ?.sortedDescending()
            ?: emptyList()
}
