package com.afterow.sanyaoyi.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 备份核心：把「卦例数据库 + 用户偏好」导出为一个自描述、版本化的 JSON，
 * 也可从该 JSON 恢复。供「本地导出/导入」与「WebDAV 上传/下载」共用。
 *
 * 设计要点：
 * - 格式带 format/version 头，导入前校验，拒绝非本应用或不兼容的备份；
 * - 偏好按「文件名 → key/value（带类型）」完整还原，覆盖写入，避免类型丢失；
 * - 卦例导入采用「按内容指纹合并去重」：同一卦例（来源+时间+三爻+动爻）只保留一条，
 *   不覆盖、不删除设备上已有数据，避免误导入造成数据丢失；
 * - 所有方法都是纯 IO，调用方需自行切到后台线程。
 */
object BackupManager {
    const val FORMAT = "sanyaoyi-backup"
    const val VERSION = 1

    /** 纳入备份的用户偏好文件（学堂书籍为只读 assets，无需备份；book_reader 含阅读进度/字号/主题） */
    private val PREF_FILES = listOf("paipan", "bazi", "appearance", "record_drafts", "book_reader")

    data class Summary(
        val recordCount: Int,
        val prefCount: Int,
        val exportedAt: String,
        val appVersion: String
    )

    class BackupException(message: String) : Exception(message)

    /** 读取当前数据，导出为 JSON 字符串（后台线程调用） */
    fun export(context: Context, appVersion: String): String {
        val dao = AppDatabase.get(context.applicationContext).recordDao()
        val records = dao.getAll()

        val root = JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", java.time.LocalDateTime.now().toString())
            put("appVersion", appVersion)
        }

        val arr = JSONArray()
        records.forEach { r ->
            arr.put(JSONObject().apply {
                put("createdAt", r.createdAt)
                put("source", r.source)
                put("dateTime", r.dateTime)
                put("lines", r.lines)
                put("changingLines", r.changingLines)
                put("chart", r.chart)
                put("manGua", r.manGua)
                put("bianGua", r.bianGua)
                put("question", r.question)
                put("judgment", r.judgment)
                put("feedback", r.feedback)
                put("verification", r.verification)
                put("verifyDate", r.verifyDate)
            })
        }
        root.put("records", arr)

        val prefsObj = JSONObject()
        PREF_FILES.forEach { name ->
            val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
            val entry = JSONObject()
            prefs.all.forEach { (key, value) ->
                entry.put(key, encodePrefValue(value))
            }
            prefsObj.put(name, entry)
        }
        root.put("prefs", prefsObj)
        return root.toString()
    }

    /** 仅解析概览，不写入；导入前给用户确认用。后台线程调用 */
    fun inspect(json: String): Summary {
        val root = parseAndValidate(json)
        return Summary(
            recordCount = root.optJSONArray("records")?.length() ?: 0,
            prefCount = run {
                val prefs = root.optJSONObject("prefs") ?: return@run 0
                (0 until prefs.length()).sumOf { prefs.optJSONObject(prefs.names()?.getString(it) ?: "")?.length() ?: 0 }
            },
            exportedAt = root.optString("exportedAt", ""),
            appVersion = root.optString("appVersion", "")
        )
    }

    /**
     * 从 JSON 恢复（后台线程调用）。
     * @return Pair(新增卦例数, 跳过重复数)
     */
    fun import(context: Context, json: String): Pair<Int, Int> {
        val root = parseAndValidate(json)
        val appContext = context.applicationContext
        val dao = AppDatabase.get(appContext).recordDao()

        val existingFingerprints = dao.getAll().map { fingerprint(it) }.toHashSet()
        var added = 0
        var skipped = 0
        val toInsert = mutableListOf<DivinationRecord>()

        root.optJSONArray("records")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val record = DivinationRecord(
                    createdAt = o.optLong("createdAt"),
                    source = o.optString("source", RecordSource.MANUAL),
                    dateTime = o.optString("dateTime", ""),
                    lines = o.optString("lines", ""),
                    changingLines = o.optString("changingLines", ""),
                    chart = o.optString("chart", ""),
                    manGua = o.optString("manGua", ""),
                    bianGua = o.optString("bianGua", ""),
                    question = o.optString("question", ""),
                    judgment = o.optString("judgment", ""),
                    feedback = o.optString("feedback", ""),
                    verification = o.optString("verification", Verification.PENDING),
                    verifyDate = o.optString("verifyDate", "")
                )
                val fp = fingerprint(record)
                if (existingFingerprints.contains(fp)) {
                    skipped++
                } else {
                    existingFingerprints.add(fp)
                    toInsert.add(record)
                    added++
                }
            }
        }
        if (toInsert.isNotEmpty()) dao.insertAll(toInsert)

        root.optJSONObject("prefs")?.let { prefsObj ->
            for (i in 0 until prefsObj.length()) {
                val fileName = prefsObj.names()?.getString(i) ?: continue
                // 只还原白名单内的偏好，拒绝备份文件夹带的未知偏好
                if (fileName !in PREF_FILES) continue
                val entry = prefsObj.optJSONObject(fileName) ?: continue
                val editor = appContext.getSharedPreferences(fileName, Context.MODE_PRIVATE).edit()
                for (j in 0 until entry.length()) {
                    val key = entry.names()?.getString(j) ?: continue
                    val wrapper = entry.optJSONObject(key) ?: continue
                    applyPrefValue(editor, key, wrapper)
                }
                editor.apply()
            }
        }
        return added to skipped
    }

    private fun parseAndValidate(json: String): JSONObject {
        val root = runCatching { JSONObject(json) }
            .getOrElse { throw BackupException("备份文件格式错误，不是有效的 JSON") }
        if (root.optString("format") != FORMAT) {
            throw BackupException("这不是三爻易的备份文件")
        }
        val version = root.optInt("version", -1)
        if (version < 1 || version > VERSION) {
            throw BackupException("备份版本不兼容（文件版本 $version，当前支持 $VERSION）")
        }
        return root
    }

    /** 卦例去重指纹：除自增 id、createdAt 外的业务字段组合 */
    private fun fingerprint(r: DivinationRecord): String = listOf(
        r.source, r.dateTime, r.lines, r.changingLines, r.chart,
        r.manGua, r.bianGua, r.question, r.judgment, r.feedback,
        r.verification, r.verifyDate
    ).joinToString("\u0001")

    private fun encodePrefValue(value: Any?): JSONObject = JSONObject().apply {
        when (value) {
            is String -> put("t", "s").put("v", value)
            is Int -> put("t", "i").put("v", value)
            is Long -> put("t", "l").put("v", value)
            is Boolean -> put("t", "b").put("v", value)
            is Float -> put("t", "f").put("v", value.toDouble())
            is Set<*> -> {
                val arr = JSONArray()
                value.forEach { arr.put(it.toString()) }
                put("t", "set").put("v", arr)
            }
            else -> put("t", "null")
        }
    }

    private fun applyPrefValue(editor: SharedPreferences.Editor, key: String, w: JSONObject) {
        when (w.optString("t")) {
            "s" -> editor.putString(key, w.optString("v"))
            "i" -> editor.putInt(key, w.optInt("v"))
            "l" -> editor.putLong(key, w.optLong("v"))
            "b" -> editor.putBoolean(key, w.optBoolean("v"))
            "f" -> editor.putFloat(key, w.optDouble("v").toFloat())
            "set" -> {
                val arr = w.optJSONArray("v") ?: return
                val set = mutableSetOf<String>()
                for (i in 0 until arr.length()) set.add(arr.optString(i))
                editor.putStringSet(key, set)
            }
        }
    }
}
