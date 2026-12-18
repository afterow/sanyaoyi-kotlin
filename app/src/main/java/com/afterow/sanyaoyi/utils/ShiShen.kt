package com.afterow.sanyaoyi.utils

import android.content.Context
import org.json.JSONObject

/** 十神释义，文案取自问真八字站内同名弹窗 */
object ShiShen {

    data class Desc(val tip: String, val classic: String, val detail: String)

    @Volatile
    private var map: Map<String, Desc>? = null

    /** Application context，仅用于首次取描述时懒加载 assets，避免拖慢冷启动 */
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun load(context: Context) {
        if (map != null) return
        runCatching {
            val text = context.assets.open("shishen_desc.json")
                .bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val result = LinkedHashMap<String, Desc>()
            root.keys().forEach { key ->
                val o = root.optJSONObject(key) ?: return@forEach
                result[key] = Desc(
                    tip = o.optString("tip").replace("\\n", "\n"),
                    classic = o.optString("gujue").replace("\\n", "\n"),
                    detail = o.optString("shishen").replace("\\n", "\n")
                )
            }
            map = result
        }
    }

    /** 首次访问描述时按需加载（双重检查锁，只解析一次） */
    private fun ensureLoaded() {
        if (map != null) return
        val ctx = appContext ?: return
        synchronized(this) {
            if (map == null) load(ctx)
        }
    }

    fun desc(name: String): Desc? {
        ensureLoaded()
        return map?.get(name)
    }

    /** 十神所属五行往来：官杀、财、印、食伤、比劫 */
    fun categoryOf(name: String): String = when (name) {
        "比肩", "劫财" -> "比劫"
        "食神", "伤官" -> "食伤"
        "偏财", "正财" -> "财星"
        "七杀", "正官" -> "官杀"
        "偏印", "正印" -> "印星"
        else -> ""
    }
}
