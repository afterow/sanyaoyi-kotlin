package com.afterow.sanyaoyi.glossary

import android.content.Context
import org.json.JSONObject

/**
 * 盘面术语 → 古籍原文索引。
 *
 * 数据由 `tools/build_glossary.py` 从仓库自带的 217 册古籍正文里检索生成，
 * 落在 assets/glossary.json：每个术语最多 3 条引文，带书名、章节、字符偏移与摘句，
 * 偏移与阅读器显示文本同一坐标系，点「读原文」可精确跳到那一段。
 *
 * 这里只做读取与懒加载，解析一次后常驻内存（整份索引约 57KB）。
 */
object Glossary {

    /** 十神本名 */
    val SHISHEN = listOf("比肩", "劫财", "食神", "伤官", "偏财", "正财", "七杀", "正官", "偏印", "正印")

    /** 十神别称（古籍常用写法） */
    val SHISHEN_ALIAS = listOf("偏官", "枭神", "印绶", "阳刃")

    /** 十神合称 */
    val SHISHEN_GROUP = listOf("官杀", "财星", "食伤", "印星", "比劫")

    /** 归入「十神」分类的全部词 */
    val SHISHEN_ALL: Set<String> get() = (SHISHEN + SHISHEN_ALIAS + SHISHEN_GROUP).toSet()

    /** 一条古籍出处 */
    data class Source(
        /** 书名，如《三命通会》 */
        val book: String,
        /** 封面 id，如 m_5 */
        val cover: String,
        /** 所属章节标题，可能为空 */
        val chapter: String,
        /** 术语在正文中的字符偏移 */
        val offset: Int,
        /** 摘句（含术语原文） */
        val snippet: String,
        /** 正文里实际出现的写法：古籍常省字（「十灵」代「十灵日」），高亮按它来 */
        val anchor: String = ""
    ) {
        /** 展示用的出处行：书名 · 章节 */
        val label: String
            get() = if (chapter.isBlank()) "《$book》" else "《$book》· $chapter"
    }

    @Volatile
    private var map: Map<String, List<Source>>? = null

    /** Application context，仅用于首次取索引时懒加载 assets */
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun load(context: Context) {
        if (map != null) return
        runCatching {
            val text = context.assets.open("glossary.json").bufferedReader().use { it.readText() }
            val terms = JSONObject(text).optJSONObject("terms") ?: return
            val result = HashMap<String, List<Source>>(terms.length() * 2)
            terms.keys().forEach { term ->
                val node = terms.optJSONObject(term) ?: return@forEach
                val arr = node.optJSONArray("src") ?: return@forEach
                val list = ArrayList<Source>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list += Source(
                        book = o.optString("b"),
                        cover = o.optString("c"),
                        chapter = o.optString("h"),
                        offset = o.optInt("o", -1),
                        snippet = o.optString("s"),
                        anchor = o.optString("a")
                    )
                }
                if (list.isNotEmpty()) result[term] = list
            }
            map = result
        }
    }

    /** 首次访问时按需加载（双重检查锁，只解析一次） */
    private fun ensureLoaded() {
        if (map != null) return
        val ctx = appContext ?: return
        synchronized(this) {
            if (map == null) load(ctx)
        }
    }

    /** 某术语的古籍出处；没有收录时返回空表 */
    fun sources(term: String): List<Source> {
        ensureLoaded()
        return map?.get(term).orEmpty()
    }

    /** 是否收录了该术语的原文（用于决定要不要显示「古籍原文」小节） */
    fun hasSources(term: String): Boolean = sources(term).isNotEmpty()

    /** 已收录的全部术语，按书里出现顺序（神煞 → 十神 → 命理）排好给「术语索引」用 */
    fun terms(): List<String> {
        ensureLoaded()
        return order.filter { map?.containsKey(it) == true }
    }

    /** 索引里的术语总数 */
    fun termCount(): Int = terms().size

    /**
     * 索引内的排列顺序：神煞（按盘面显示序）→ 十神 → 十神别称合称 → 命理结构词，
     * 最后兜底收未知词，保证不会漏。
     */
    private val order: List<String> by lazy {
        val known = com.afterow.sanyaoyi.utils.ShenSha.ALL_NAMES + SHISHEN + SHISHEN_ALIAS + SHISHEN_GROUP
        val extra = (map?.keys ?: emptySet()).filter { it !in known }.sorted()
        (known + extra).distinct()
    }
}
