package com.afterow.sanyaoyi

/**
 * 学堂阅读器 · 目录解析器。
 * 古籍原文没有统一「第 N 章」标记，标题形态多样：
 *   - 《论 日 为 主》 / 【释六十甲子性质】  书名号 / 方括号包裹
 *   - 卷一 / 卷上 / 李虚中命书卷上          卷次
 *   - 一、天道 / 二十八、顺逆               中文序号 + 短标题
 *   - 天干篇 / 起例问答 / 论五行生成        短行标题（2~12 字，整行）
 * 这里按行扫描，命中任一规则且长度受限的行视为标题，并计算其在全文中的字符偏移，
 * 供阅读器点击目录精确跳转。
 */
object BookToc {

    data class Item(val title: String, val offset: Int)

    // 书名号/六角括号包裹：整行基本就是标题，后面最多跟 6 个字（如作者署名）
    private val reBracket = Regex("^[《【][^》】]{1,16}[》][\\s　]{0,4}\\S{0,6}$|^[【][^】]{1,16}[】][\\s　]{0,4}\\S{0,6}$")
    // 卷次：卷一 / 卷上 / ……卷上（前面可有少量文字）
    private val reJuan = Regex("^.{0,8}卷[一二三四五六七八九十百上中下]{1,4}.*$")
    // 中文数字序号：一、xxx / 二十八、xxx
    private val reNum = Regex("^[一二三四五六七八九十百]{1,4}[、.．]\\s*\\S{1,14}$")
    // 第X章/回/篇/节
    private val reChapter = Regex("^第[一二三四五六七八九十百0-9]{1,4}[章回篇节卷]\\s*\\S{0,14}$")

    /**
     * @param text 已做缩进清洗的正文（与阅读器显示文本一致）
     * @return 目录项列表（含 offset）；若解析结果过少则返回空列表，阅读器改用「按页分段」兜底
     */
    fun parse(text: String): List<Item> {
        val result = mutableListOf<Item>()
        var offset = 0
        for (raw in text.split('\n')) {
            val line = raw.trim(' ', '　')
            val compact = line.replace(Regex("[\\s　]"), "")
            if (compact.isNotEmpty() && isTitle(compact)) {
                // 去掉包裹符号与书名号内空格，作为干净标题展示
                val title = cleanTitle(compact)
                if (title.length in 2..18) {
                    result.add(Item(title, offset))
                }
            }
            offset += raw.length + 1 // +1 为 \n
        }
        // 相邻重复标题去重（原文常见目录区 + 正文区各出现一次）
        var dedup = result.distinctBy { it.title }
        // 目录过多通常是正文短句被误判为「一、xxx」序号标题。
        // 超过 MAX_USEFUL 项时，只保留最结构化的三类：书名号 / 卷次 / 第X章回篇节；
        // 若仍超限（如整篇目录表在正文重复），判定为无有效目录，交阅读器按页翻兜底。
        if (dedup.size > MAX_USEFUL) {
            val structural = dedup.filter { isStructuralTitle(it.title) }
            dedup = if (structural.size in 2..MAX_USEFUL) structural else emptyList()
        }
        // 至少 2 项才认为是有效目录
        return if (dedup.size >= 2) dedup else emptyList()
    }

    private fun isTitle(s: String): Boolean {
        if (reBracket.matches(s)) return true
        if (reJuan.matches(s) && s.length <= 20) return true
        if (reNum.matches(s)) return true
        if (reChapter.matches(s)) return true
        // 短行整行标题：2~12 字，且以常见标题字收尾
        if (s.length in 2..12 && s.matches(Regex(".*(篇|论|赋|诀|歌|序|例|述|说|辨|解|篇上|篇下)$"))) {
            return true
        }
        return false
    }

    private fun cleanTitle(s: String): String =
        s.replace(Regex("[《》【】]"), "")
            .replace(Regex("^第[一二三四五六七八九十百0-9]{1,4}[章回篇节卷]"), "")
            .trim(' ', '　', '.', '．', '、')

    /** 目录项超过此值视为误判，收紧到结构化标题；收紧后仍超限则返回空 */
    private const val MAX_USEFUL = 120

    /**
     * 结构化标题：书名号 / 卷次 / 第X章回篇节 / …序赋诀歌论。
     * 注意刻意不含 reNum（一、xxx）——超长目录里它几乎都是正文列举句。
     */
    private fun isStructuralTitle(title: String): Boolean =
        reJuan.matches(title) || reChapter.matches(title) ||
            title.matches(Regex(".{0,10}(序|赋|篇|诀|歌|论)$")) ||
            (title.length <= 16 && title.matches(Regex(".*[》】]$")))
}
