package com.afterow.sanyaoyi.utils

import android.content.Context
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.tyme.eightchar.EightChar
import com.tyme.sixtycycle.SixtyCycle
import org.json.JSONObject

/**
 * 神煞引擎：共 74 项 = 问真同口径 55 项 + 古籍补判 19 项（`EXTRA_NAMES`），显示顺序见 `ORDER`。
 *
 * 问真同口径 55 项与「问真八字」线上排盘（pcbz.iwzwh.com）对齐：取用规则来自问真站内各神煞的
 * 「查法」说明，并用其 2500 个随机盘、每盘 60 个干支的结果做全量比对（见 `ShenShaBulkTest`）。
 *
 * 补判 19 项为《三命通会》《渊海子平》《五行精纪》《神峰通考》等原文明载、而问真盘面未收的神煞，
 * 全部由本类与 `ShenShaRules` 的纯函数公式推算；问真不出这几项，故不参与问真样本比对。
 *
 * 位置规则：
 *  - 以年支查者只落月、日、时（问真「以年支查余三支」）；
 *  - 以年、日支同查者，年支部分不落年柱，日支部分不落日柱；
 *  - 以年柱纳音查者（学堂、词馆、正学堂、正词馆）不落年柱；
 *  - 空亡按年柱旬空与日柱旬空之并集，四柱皆可落；
 *  - 日柱整柱类（八专日、十灵日、魁罡日……）只落日柱；
 *  - 日时组合类（拱禄、拱贵、隔角）落日、时两柱，时柱未知则不判。
 */
object ShenSha {

    private val STEMS = "甲乙丙丁戊己庚辛壬癸"
    private val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"

    /** 显示顺序（74 项）：问真同柱内的先后顺序在前，补判项按吉凶就近插入 */
    private val ORDER: List<String> = listOf(
        "阴差阳错", "天乙贵人", "国印贵人", "福星贵人", "天福贵人", "太极贵人", "三奇贵人", "日德",
        "日贵", "文昌贵人", "八专日", "九丑日", "天厨贵人", "天罗地网", "天德贵人", "月德贵人",
        "德秀贵人", "十灵日", "六秀日", "孤鸾煞", "天德合", "魁罡日", "红艳煞", "阴阳煞",
        "勾绞煞", "月德合", "月空", "正词馆", "正学堂", "羊刃", "空亡", "截路空亡",
        "地转日", "禄神", "暗禄", "禄九天", "金舆", "拱禄", "拱贵", "天转日",
        "天赦日", "飞刃", "四废日", "流霞", "童子煞", "寡宿", "灾煞", "官符煞",
        "死符煞", "暗金的煞", "六厄", "雷霆煞", "劫煞", "驿马", "攀鞍", "孤辰",
        "隔角", "亡神", "红鸾", "天喜", "桃花", "元辰", "丧门", "吊客",
        "天医", "病符煞", "披麻", "华盖", "将星", "血刃", "十恶大败", "词馆",
        "学堂", "金神",
    )
    private val orderIndex: Map<String, Int> =
        ORDER.withIndex().associate { (i, n) -> n to i }

    /** 全部神煞名（盘面显示顺序），供术语索引按同一顺序列出 */
    val ALL_NAMES: List<String> get() = ORDER

    /** 问真盘面未收、按古籍原文补判的神煞全集；全部纯公式推算，弹窗评语标题据此显示为「精评」 */
    val EXTRA_NAMES: List<String> = listOf(
        "三奇贵人", "日德", "日贵", "拱禄", "拱贵", "六厄",
        "天福贵人", "攀鞍", "暗金的煞", "雷霆煞", "阴阳煞", "截路空亡", "病符煞",
        "月空", "暗禄", "禄九天", "官符煞", "死符煞", "隔角"
    )

    /** 天罗地网：戌亥互见为天罗，辰巳互见为地网 */
    private val tianLuoDiWang = mapOf("戌" to "亥", "亥" to "戌", "辰" to "巳", "巳" to "辰")

    private fun branchOf(index: Int): String = BRANCHES[((index % 12) + 12) % 12].toString()

    // ===== 日柱整柱类（问真「查日柱」） =====

    private val baZhuan = setOf(
        "甲寅", "乙卯", "丁未", "戊戌", "己未", "庚申", "辛酉", "癸丑"
    )

    private val shiLing = setOf(
        "甲辰", "乙亥", "丙辰", "丁酉", "戊午", "庚戌", "庚寅", "辛亥", "壬寅", "癸未"
    )

    private val guLuan = setOf(
        "甲寅", "乙巳", "丙午", "丁巳", "戊午", "戊申", "辛亥", "壬子"
    )

    private val kuiGang = setOf("戊戌", "庚辰", "庚戌", "壬辰")

    private val yinYangCuo = setOf(
        "丙子", "丙午", "丁丑", "丁未", "戊寅", "戊申",
        "辛卯", "辛酉", "壬辰", "壬戌", "癸巳", "癸亥"
    )

    private val shiEDaBai = setOf(
        "甲辰", "乙巳", "壬申", "丙申", "丁亥",
        "庚辰", "戊戌", "癸亥", "辛巳", "己丑"
    )

    private val jiuChou = setOf(
        "丁酉", "戊子", "戊午", "己卯", "己酉", "辛卯", "辛酉", "壬子", "壬午"
    )

    private val liuXiu = setOf("丙午", "丁未", "戊子", "戊午", "己丑", "己未")

    private val jinShen = setOf("乙丑", "己巳", "癸酉")

    private val tianShe = mapOf("春" to "戊寅", "夏" to "甲午", "秋" to "戊申", "冬" to "甲子")

    private val tianZhuan = mapOf("春" to "乙卯", "夏" to "丙午", "秋" to "辛酉", "冬" to "壬子")

    private val diZhuan = mapOf("春" to "辛卯", "夏" to "戊午", "秋" to "癸酉", "冬" to "丙子")

    private val siFei = mapOf(
        "春" to setOf("庚申", "辛酉"),
        "夏" to setOf("壬子", "癸亥"),
        "秋" to setOf("甲寅", "乙卯"),
        "冬" to setOf("丙午", "丁巳")
    )

    // ===== 古籍补判神煞的整柱 / 组合常量（《三命通会》等原文明载，问真盘面未收） =====

    /** 日德五日：甲寅、丙辰、戊辰、庚辰、壬戌（卷六·日德） */
    private val riDe = setOf("甲寅", "丙辰", "戊辰", "庚辰", "壬戌")

    /** 日贵四日：丁酉、丁亥、癸巳、癸卯，自坐天乙（卷六·日贵） */
    private val riGui = setOf("丁酉", "丁亥", "癸巳", "癸卯")

    /** 三奇贵人：年月日或月日时三柱天干顺布（卷三·论三奇） */
    private val sanQi = listOf("甲戊庚", "乙丙丁", "辛壬癸", "壬癸辛")

    /** 拱禄：日时同干虚拱临官之禄（卷六·拱禄拱贵） */
    private val gongLu = setOf("癸亥癸丑", "癸丑癸亥", "丁巳丁未", "己未己巳", "戊辰戊午")

    /** 拱贵：日时同干虚拱官贵，兼天乙（卷六·拱禄拱贵） */
    private val gongGui = setOf("甲申甲戌", "乙未乙酉", "甲寅甲子", "戊申戊午", "辛丑辛卯")

    /** 四柱各自的神煞，顺序为年、月、日、时；male 用于元辰（阳男阴女／阴男阳女） */
    fun calculate(eightChar: EightChar, male: Boolean = true): List<List<String>> =
        compute(listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour), male)

    /** 在四柱之外追加若干柱（大运、流年、流月、流日）一起推神煞 */
    fun calculateWith(
        eightChar: EightChar,
        extras: List<SixtyCycle>,
        male: Boolean = true
    ): List<List<String>> =
        compute(listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour) + extras, male)

    /** 供测试／样本比对使用：直接以「甲子」这样的干支名推神煞 */
    internal fun computeByName(names: List<String>, male: Boolean): List<List<String>> =
        compute(names.map { SixtyCycle(it) }, male)

    private fun compute(pillars: List<SixtyCycle>, male: Boolean): List<List<String>> {
        val stems = pillars.map { it.heavenStem.name }
        val branches = pillars.map { it.earthBranch.name }
        val codes = pillars.map { it.name }
        val dayStem = stems[2]
        val yearStem = stems[0]
        val dayBranch = branches[2]
        val yearBranch = branches[0]
        val monthBranch = branches[1]
        val yearSound = pillars[0].sound.name
        val dayPillar = pillars[2].name

        val result = List(pillars.size) { mutableListOf<String>() }

        fun add(index: Int, name: String) {
            if (index in result.indices && name !in result[index]) result[index].add(name)
        }

        fun addCodes(name: String, codeSet: Set<String>, skipYear: Boolean, skipDay: Boolean) {
            if (codeSet.isEmpty()) return
            codes.forEachIndexed { index, code ->
                if (code !in codeSet) return@forEachIndexed
                if (index < 4) {
                    if (skipYear && index == 0) return@forEachIndexed
                    if (skipDay && index == 2) return@forEachIndexed
                }
                add(index, name)
            }
        }

        /** 按地支（单支）落位，规则同 [addCodes] */
        fun addBranch(name: String, branch: String, skipYear: Boolean, skipDay: Boolean) {
            branches.forEachIndexed { index, b ->
                if (b != branch) return@forEachIndexed
                if (index < 4) {
                    if (skipYear && index == 0) return@forEachIndexed
                    if (skipDay && index == 2) return@forEachIndexed
                }
                add(index, name)
            }
        }

        /** 目标字（干或支，干支不重）出现在哪些柱 */
        fun addTargets(name: String, targets: Set<String>, skipYear: Boolean, skipDay: Boolean) {
            if (targets.isEmpty()) return
            stems.indices.forEach { index ->
                if (stems[index] !in targets && branches[index] !in targets) return@forEach
                if (index < 4) {
                    if (skipYear && index == 0) return@forEach
                    if (skipDay && index == 2) return@forEach
                }
                add(index, name)
            }
        }

        // ===== 公式与映射规则（含三合、月支、十干各系，由 ShenShaRules 按基准字给目标干/支） =====
        ShenShaRules.RULES.forEach { (name, rule) ->
            rule.entries.forEach { entry ->
                val targets = entry.map[entry.base.keyOf(stems, branches)] ?: return@forEach
                addTargets(
                    name, targets,
                    skipYear = entry.base == ShenShaRules.Base.YEAR_BRANCH,
                    skipDay = entry.base == ShenShaRules.Base.DAY_BRANCH
                )
            }
        }

        // ===== 问真同口径的位置与整柱规则 =====

        // 空亡：年柱旬空 ∪ 日柱旬空，四柱皆可落
        val kong = xunKong(pillars[0]) + xunKong(pillars[2])
        addCodes("空亡", codes.filter { it[1] in kong }.toSet(), false, false)

        // 天罗地网：戌见亥、亥见戌为天罗，辰见巳、巳见辰为地网
        tianLuoDiWang[yearBranch]?.let { addBranch("天罗地网", it, skipYear = true, skipDay = false) }
        tianLuoDiWang[dayBranch]?.let { addBranch("天罗地网", it, skipYear = false, skipDay = true) }

        // 元辰：阳男阴女顺数七位、阴男阳女顺数五位（以年支阴阳定男女命顺逆）
        val yearStemYang = yearStem in "甲丙戊庚壬"
        val yuanOffset = if (male == yearStemYang) 7 else 5
        addBranch("元辰", branchOf(BRANCHES.indexOf(yearBranch) + yuanOffset), skipYear = true, skipDay = false)

        // 学堂、词馆：以年柱纳音取长生、临官，不落年柱；本柱纳音与年命同五行者为「正」
        val yearElement = elementOf(yearSound)
        val birth = ShenShaRules.soundBirth(yearElement)
        val linGuan = branchOf(BRANCHES.indexOf(birth) + 3)
        for (index in 1 until pillars.size) {
            val name = when (branches[index]) {
                birth -> if (elementOf(pillars[index].sound.name) == yearElement) "正学堂" else "学堂"
                linGuan -> if (elementOf(pillars[index].sound.name) == yearElement) "正词馆" else "词馆"
                else -> null
            }
            if (name != null) add(index, name)
        }

        // 季节（以月支所属三会方定春夏秋冬）
        val season = when (monthBranch) {
            in listOf("寅", "卯", "辰") -> "春"
            in listOf("巳", "午", "未") -> "夏"
            in listOf("申", "酉", "戌") -> "秋"
            else -> "冬"
        }

        // 天赦日、天转日、地转日、四废日：按季节与日柱组合，只落日柱
        if (dayPillar == tianShe[season]) add(2, "天赦日")
        if (dayPillar == tianZhuan[season]) add(2, "天转日")
        if (dayPillar == diZhuan[season]) add(2, "地转日")
        if (dayPillar in siFei.getValue(season)) add(2, "四废日")

        // 日柱整柱类（查日柱，只落日柱）
        if (dayPillar in baZhuan) add(2, "八专日")
        if (dayPillar in shiLing) add(2, "十灵日")
        if (dayPillar in guLuan) add(2, "孤鸾煞")
        if (dayPillar in kuiGang) add(2, "魁罡日")
        if (dayPillar in liuXiu) add(2, "六秀日")
        if (dayPillar in yinYangCuo) add(2, "阴差阳错")
        if (dayPillar in shiEDaBai) add(2, "十恶大败")
        if (dayPillar in jiuChou) add(2, "九丑日")

        // 金神、童子煞：查日、时两支（金神查干支、童子煞查支），只看原局日、时两柱
        val childBranches = (if (season == "春" || season == "秋") "寅子" else "卯未辰").toSet() +
            when (yearElement) {
                "金", "木" -> setOf("午", "卯")
                "水", "火" -> setOf("酉", "戌")
                "土" -> setOf("辰", "巳")
                else -> emptySet()
            }
        for (index in 2 until minOf(4, pillars.size)) {
            if (pillars[index].name in jinShen) add(index, "金神")
            if (branches[index] in childBranches) add(index, "童子煞")
        }

        // ===== 古籍补判项（EXTRA_NAMES）中需按特定柱位或干支相对位置判定者 =====

        // 日德、日贵、阴阳煞：只查日柱，落日柱
        if (dayPillar in riDe) add(2, "日德")
        if (dayPillar in riGui) add(2, "日贵")
        if (dayPillar == "丙子" || dayPillar == "戊午") add(2, "阴阳煞")

        // 截路空亡：日干五鼠遁壬癸时所临支对，只以日取时（只落原局时柱）
        if (pillars.size >= 4 && branches[3] in ShenShaRules.jieLuBranches(dayStem)) {
            add(3, "截路空亡")
        }

        // 官符煞：从太岁数起第五辰（年支 + 4），原局只落日、时两柱（不落年、月柱），大运流年一并加算
        val guanFuBranch = branchOf(BRANCHES.indexOf(yearBranch) + 4)
        branches.forEachIndexed { index, br ->
            if (index != 0 && index != 1 && br == guanFuBranch) add(index, "官符煞")
        }

        // 日时组合类：拱禄、拱贵、隔角均只落日、时两柱（时柱未知则不判）
        if (pillars.size >= 4) {
            val dayHour = pillars[2].name + pillars[3].name
            if (dayHour in gongLu) {
                add(2, "拱禄")
                add(3, "拱禄")
            }
            if (dayHour in gongGui) {
                add(2, "拱贵")
                add(3, "拱贵")
            }
            // 隔角：《神峰通考》日与时隔一字（时支为日支后二位）
            val hourAfterDay = ((BRANCHES.indexOf(branches[3]) - BRANCHES.indexOf(dayBranch)) % 12 + 12) % 12
            if (hourAfterDay == 2) {
                add(2, "隔角")
                add(3, "隔角")
            }
        }

        // 三奇贵人：年月日或月日时三柱天干顺布，落这三柱
        val headCount = minOf(4, pillars.size)
        for (start in 0..headCount - 3) {
            if (stems.subList(start, start + 3).joinToString("") in sanQi) {
                for (index in start until start + 3) add(index, "三奇贵人")
            }
        }

        return result.map { names -> names.sortedBy { orderIndex[it] ?: Int.MAX_VALUE } }
    }

    /** 取一柱所在旬的空亡两支 */
    private fun xunKong(pillar: SixtyCycle): String {
        val stemIndex = STEMS.indexOf(pillar.heavenStem.name)
        val branchIndex = BRANCHES.indexOf(pillar.earthBranch.name)
        if (stemIndex < 0 || branchIndex < 0) return ""
        val firstBranch = (branchIndex - stemIndex + 12) % 12
        val voidStart = (firstBranch + 10) % 12
        return "${BRANCHES[voidStart]}${BRANCHES[(voidStart + 1) % 12]}"
    }

    /** 纳音名（如「天河水」）取五行字 */
    private fun elementOf(soundName: String): String {
        for (ch in soundName) {
            if (ch in "金木水火土") return ch.toString()
        }
        return ""
    }

    // ===== 释义文案（assets/shensha_desc.json：问真精评与古籍补判释义） =====

    data class Desc(
        val comment: String,       // 精评
        val classics: List<String>, // 古诀，一首一条；有多首时弹窗逐首列出
        val rule: String,          // 查法
        val detail: String         // 详解
    ) {
        /** 全部古诀按空行合并，供弹窗与分享共用 */
        val classic: String get() = classics.filter { it.isNotBlank() }.joinToString("\n\n")
    }

    @Volatile
    private var descMap: Map<String, Desc>? = null

    /** Application context，仅用于首次取描述时懒加载 assets，避免拖慢冷启动 */
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 从 assets 载入神煞释义文案，应用启动时调用一次即可 */
    fun loadDescriptions(context: Context) {
        if (descMap != null) return
        try {
            val text = context.assets.open("shensha_desc.json")
                .bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val map = LinkedHashMap<String, Desc>()
            root.keys().forEach { key ->
                val o = root.optJSONObject(key) ?: return@forEach
                // classic 可写单首字符串，也可用 classics 数组写多首
                val verses = mutableListOf<String>()
                o.optString("classic").takeIf { it.isNotBlank() }?.let { verses += it }
                o.optJSONArray("classics")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let { verses += it }
                    }
                }
                map[key] = Desc(
                    comment = o.optString("comment").replace("\\n", "\n"),
                    classics = verses.map { it.replace("\\n", "\n") },
                    rule = o.optString("rule").replace("\\n", "\n"),
                    detail = o.optString("detail").replace("\\n", "\n")
                )
            }
            descMap = map
        } catch (_: Exception) {
            // 读取失败时保持 descMap 为 null，后续访问时由 ensureLoaded 重试
        }
    }

    /** 首次访问描述时按需加载（双重检查锁，只解析一次） */
    private fun ensureLoaded() {
        if (descMap != null) return
        val ctx = appContext ?: return
        synchronized(this) {
            if (descMap == null) loadDescriptions(ctx)
        }
    }

    fun desc(name: String): Desc? {
        ensureLoaded()
        return descMap?.get(name)
    }

    /** 一句话精评，缺省时退回内置简释 */
    fun describe(name: String): String {
        ensureLoaded()
        val d = descMap?.get(name)
        if (d != null && d.comment.isNotBlank()) return d.comment
        return fallback[name] ?: ""
    }

    fun kindOf(name: String): String = when (name) {
        in jiShen -> "吉神"
        in xiongSha -> "凶煞"
        else -> "中性"
    }

    fun categoryOf(name: String): String = categories[name] ?: "杂煞"

    /** 问真把神煞名统一处理成金褐色 */
    @Suppress("UNUSED_PARAMETER")
    fun colorOf(name: String): Int = AppColors.c(R.color.c_b2955d)

    private val jiShen = setOf(
        "天乙贵人", "太极贵人", "天德贵人", "天德合", "月德贵人", "月德合",
        "德秀贵人", "福星贵人", "国印贵人", "天厨贵人", "文昌贵人", "词馆",
        "学堂", "正学堂", "正词馆", "禄神", "金舆", "将星", "天医", "天赦日",
        "三奇贵人", "日德", "日贵", "拱禄", "拱贵", "天福贵人", "攀鞍",
        "月空", "暗禄", "禄九天"
    )

    private val xiongSha = setOf(
        "羊刃", "飞刃", "血刃", "流霞", "灾煞", "劫煞", "亡神", "元辰", "空亡",
        "孤辰", "寡宿", "孤鸾煞", "红艳煞", "勾绞煞", "丧门", "吊客", "披麻",
        "天罗地网", "童子煞", "十恶大败", "八专日", "九丑日", "阴差阳错",
        "四废日", "天转日", "地转日", "魁罡日", "金神", "华盖", "六厄",
        "截路空亡", "暗金的煞", "病符煞", "官符煞", "死符煞"
    )

    private val categories = mapOf(
        "天乙贵人" to "贵人", "太极贵人" to "贵人", "天德贵人" to "贵人",
        "天德合" to "贵人", "月德贵人" to "贵人", "月德合" to "贵人",
        "德秀贵人" to "贵人", "福星贵人" to "贵人", "国印贵人" to "贵人",
        "天厨贵人" to "贵人", "天赦日" to "贵人",
        "三奇贵人" to "贵人", "日德" to "贵人", "日贵" to "贵人",
        "文昌贵人" to "文星", "词馆" to "文星", "学堂" to "文星",
        "正学堂" to "文星", "正词馆" to "文星",
        "驿马" to "动星", "红鸾" to "动星", "天喜" to "动星", "桃花" to "动星",
        "将星" to "权星", "金舆" to "权星", "禄神" to "权星", "魁罡日" to "权星",
        "拱禄" to "权星", "拱贵" to "权星",
        "华盖" to "孤星", "孤辰" to "孤星", "寡宿" to "孤星", "孤鸾煞" to "孤星",
        "天医" to "疾厄", "血刃" to "疾厄", "灾煞" to "疾厄", "亡神" to "疾厄",
        "劫煞" to "疾厄", "羊刃" to "疾厄", "飞刃" to "疾厄", "流霞" to "疾厄",
        "红艳煞" to "动星", "空亡" to "刑煞", "天罗地网" to "刑煞",
        "勾绞煞" to "刑煞", "丧门" to "刑煞", "吊客" to "刑煞", "披麻" to "刑煞",
        "童子煞" to "刑煞", "十恶大败" to "刑煞", "八专日" to "刑煞",
        "九丑日" to "刑煞", "阴差阳错" to "刑煞", "四废日" to "刑煞",
        "天转日" to "刑煞", "地转日" to "刑煞", "元辰" to "刑煞", "六厄" to "刑煞",
        "金神" to "权星",
        "天福贵人" to "贵人", "攀鞍" to "动星", "暗金的煞" to "刑煞",
        "雷霆煞" to "刑煞", "阴阳煞" to "动星", "截路空亡" to "刑煞", "病符煞" to "疾厄",
        "月空" to "贵人", "暗禄" to "权星", "禄九天" to "权星",
        "官符煞" to "刑煞", "死符煞" to "刑煞", "隔角" to "孤星"
    )

    private val fallback = mapOf(
        "天乙贵人" to "主贵人相助，遇难有人扶持，一生少凶险。",
        "太极贵人" to "主聪明好学，喜钻研玄理，有始有终。",
        "文昌贵人" to "主聪明有才华，利读书考学、著书立说。",
        "福星贵人" to "主一生福禄不缺、衣食无忧，平淡中自有安稳之福。",
        "天厨贵人" to "主食禄丰足，衣食无忧，有天赐口福。",
        "国印贵人" to "主诚实可靠、守规办事，宜掌印执权。",
        "天德贵人" to "主性格仁厚，化险为夷，不犯刑律。",
        "月德贵人" to "主处世无忧，逢凶化吉，少病少讼。",
        "德秀贵人" to "主内涵充实、才华出众，遇难呈祥。",
        "禄神" to "主身体健康、充满信心，勤劳致富。",
        "金舆" to "主得配偶或祖上之助，生活安稳富足。",
        "将星" to "主掌权有威，具领导力，宜担管理之责。",
        "驿马" to "主走动迁移、升迁调动，利外出发展。",
        "桃花" to "主人缘魅力，利交际文艺，忌因情生扰。",
        "华盖" to "主孤高清雅，喜艺术玄学，宜静修。",
        "红鸾" to "主婚喜之事，人缘佳，桃花正。",
        "天喜" to "主喜庆之事，心情舒畅，多逢吉庆。",
        "天医" to "主体质康健，宜医药之术，能解人疾苦。",
        "空亡" to "主虚而不实、成事多阻，逢吉神减吉，宜务实。",
        "元辰" to "主耗散不安，防破财与是非，宜守成。",
        "灾煞" to "主灾厄病痛，行事宜谨慎，忌涉险。",
        "劫煞" to "主破财耗损，防争夺、借贷与担保之累。",
        "亡神" to "主耗散失落，防官非、失物与心气耗损。",
        "羊刃" to "主性刚果决，宜防血光与冲动之失。",
        "飞刃" to "主意外之伤，注意交通安全与器械之险。",
        "血刃" to "主血光之伤，防跌撞、手术与利器之险。",
        "流霞" to "主产厄血疾，女性尤宜留意。",
        "孤辰" to "主孤独寡合，宜主动交游、经营亲密关系。",
        "寡宿" to "主孤寡少伴，宜多表达，经营感情与家庭。",
        "丧门" to "主孝服忧戚，亲长健康宜多留意。",
        "吊客" to "主吊问之事，宜关心亲长健康。",
        "披麻" to "主孝服之事，宜多陪伴长辈。",
        "天罗地网" to "主束缚阻碍，行事宜守，忌冒险违规。",
        "勾绞煞" to "主牵连纠葛，防是非官司与人事纠缠。",
        "童子煞" to "主事多阻碍、姻缘迟，宜修身养性。",
        "八专日" to "主身体好、情欲重，感情多波折。",
        "九丑日" to "主容貌出众而名声易损，防感情纠纷。",
        "十灵日" to "主聪慧灵透，男利文章、女利仪容。",
        "孤鸾煞" to "主夫妻多争，姻缘宜晚，宜多包容。",
        "魁罡日" to "主性刚果断、有领导才，忌身弱强出头。",
        "阴差阳错" to "主婚事多波折，宜迟婚、慎择偶。",
        "十恶大败" to "主财来财去，宜守成节用，忌投机。",
        "天赦日" to "主逢凶化吉，有过易解，宜行善积德。",
        "四废日" to "主行事多阻，宜借力他人，忌独断专行。",
        "天转日" to "主变动多，宜顺势而为，忌逆势强争。",
        "地转日" to "主根基易动，宜稳中求进。",
        "六秀日" to "主聪秀多才，仪表出众，利文名。",
        "金神" to "主性刚气锐，宜制化得宜，忌逞强。",
        "日德" to "主心地慈善、处事稳厚，逢凶有救，福禄丰厚。",
        "日贵" to "自坐天乙，主为人纯粹有仁德，得财官印助则贵。",
        "三奇贵人" to "主精神异常、博学多能；须再逢贵人才真贵。",
        "拱禄" to "日时虚拱禄位，主衣食丰足、得贵气；忌填实空亡。",
        "拱贵" to "日时虚拱官贵，主名位可期；填实则凶。",
        "六厄" to "主一生蹇滞、剥官失位，得生扶贵气可解。",
        "天福贵人" to "官星得禄名天福，主科名官职、文职功名。",
        "攀鞍" to "驿马后一辰，主功名登科、远游腾达。",
        "暗金的煞" to "吟呻破碎白衣合称，主刑耗；带贵生旺可解。",
        "雷霆煞" to "性烈而速，逢贵禄则掌法司之权，逢凶刃防惊险。",
        "阴阳煞" to "丙子、戊午阴阳和畅，主人缘情感，忌与咸池元辰同宫。",
        "截路空亡" to "行路遇水不能进，主事多阻隔，时柱逢之宜守成。",
        "病符煞" to "太岁后一辰，主疾病元气不舒，宜早调养防患。",
        "月空" to "月德之冲位，阴阳相制之辰，主吉庆富有、化解凶神。",
        "暗禄" to "禄支之六合，不见正禄而得暗合之禄，主意外福禄。",
        "禄九天" to "禄后一辰，主食天禄、居廊庙之贵。",
        "官符煞" to "太岁起数第五辰，主口舌官非，宜守法慎争。",
        "死符煞" to "病符之对冲，主刑伤病患，贵神解之可轻。",
        "隔角" to "日时支隔一字，主亲缘疏离或聚少离多，岁运引动方应。"
    )
}