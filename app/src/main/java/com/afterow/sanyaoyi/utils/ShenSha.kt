package com.afterow.sanyaoyi.utils
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

import android.content.Context
import com.tyme.eightchar.EightChar
import com.tyme.sixtycycle.SixtyCycle
import org.json.JSONObject

/**
 * 神煞，规则与「问真八字」线上排盘（pcbz.iwzwh.com）完全对齐。
 *
 * 取用规则来自问真站内每个神煞的「查法」说明，并用其 2500 个随机盘、
 * 每盘 60 个干支的神煞结果做了全量比对（见 `ShenShaBulkTest`），
 * 规则表由 `ShenShaTables` 承载（样本拟合生成，不可手改）。
 *
 * 位置规则：
 *  - 以年支查者只落月、日、时（问真「以年支查余三支」）；
 *  - 以年、日支同查者，年支部分不落年柱，日支部分不落日柱；
 *  - 以年柱纳音查者（学堂、词馆、正学堂、正词馆）不落年柱；
 *  - 空亡按年柱旬空与日柱旬空之并集，四柱皆可落；
 *  - 日柱整柱类（八专日、十灵日、魁罡日……）只落日柱。
 */
object ShenSha {

    private val STEMS = "甲乙丙丁戊己庚辛壬癸"
    private val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"

    /** 显示顺序：以问真同柱内的先后顺序为准 */
    private val ORDER: List<String> = listOf(
        "阴差阳错", "天乙贵人", "国印贵人", "福星贵人", "太极贵人", "文昌贵人", "八专日", "九丑日", "天厨贵人", "天罗地网", "天德贵人",
        "月德贵人", "德秀贵人", "十灵日", "六秀日", "孤鸾煞", "天德合", "魁罡日", "红艳煞", "勾绞煞", "月德合", "正词馆", "正学堂",
        "羊刃", "空亡", "地转日", "禄神", "金舆", "天转日", "天赦日", "飞刃", "四废日", "流霞", "童子煞", "寡宿", "灾煞", "劫煞",
        "驿马", "孤辰", "亡神", "红鸾", "天喜", "桃花", "元辰", "丧门", "吊客", "天医", "披麻", "华盖", "将星", "血刃",
        "十恶大败", "词馆", "学堂", "金神",
    )
    private val orderIndex: Map<String, Int> =
        ORDER.withIndex().associate { (i, n) -> n to i }

    /** 全部神煞名（盘面显示顺序），供术语索引按同一顺序列出 */
    val ALL_NAMES: List<String> get() = ORDER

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

        // —— 规则表（拟合自问真 60 柱全量结果） ——
        ShenShaTables.RULES.forEach { (name, rule) ->
            rule.table.forEach { (rawKey, codeStr) ->
                run {
                    val codeSet = codeStr.chunked(2).toSet()
                    if (codeSet.isEmpty()) return@run
                    val family: ShenShaTables.Family
                    val key: String
                    if (rule.family == ShenShaTables.Family.MULTI) {
                        val sep = rawKey.indexOf(':')
                        if (sep < 0) return@run
                        key = rawKey.substring(sep + 1)
                        family = when (rawKey.substring(0, sep)) {
                            "dayStem" -> ShenShaTables.Family.DAYSTEM
                            "yearStem" -> ShenShaTables.Family.YEARSTEM
                            "dayBranch" -> ShenShaTables.Family.DAYBRANCH
                            "yearBranch" -> ShenShaTables.Family.YEARBRANCH
                            else -> ShenShaTables.Family.MONTHBRANCH
                        }
                    } else {
                        family = rule.family
                        key = rawKey
                    }
                    val hit = when (family) {
                        ShenShaTables.Family.DAYSTEM -> dayStem == key
                        ShenShaTables.Family.YEARSTEM -> yearStem == key
                        ShenShaTables.Family.DAYBRANCH -> dayBranch == key
                        ShenShaTables.Family.YEARBRANCH -> yearBranch == key
                        ShenShaTables.Family.MONTHBRANCH -> monthBranch == key
                        ShenShaTables.Family.MULTI -> false
                    }
                    if (!hit) return@run
                    addCodes(
                        name, codeSet,
                        skipYear = family == ShenShaTables.Family.YEARBRANCH,
                        skipDay = family == ShenShaTables.Family.DAYBRANCH
                    )
                }
            }
        }

        // —— 空亡：年柱旬空 ∪ 日柱旬空 ——
        val kong = xunKong(pillars[0]) + xunKong(pillars[2])
        addCodes("空亡", codes.filter { it[1] in kong }.toSet(), false, false)

        // —— 天罗地网：戌见亥、亥见戌为天罗，辰见巳、巳见辰为地网 ——
        ShenShaTables.TIANLUO_YEAR[yearBranch]?.let { str ->
            addCodes("天罗地网", str.chunked(2).toSet(), skipYear = true, skipDay = false)
        }
        ShenShaTables.TIANLUO_DAY[dayBranch]?.let { str ->
            addCodes("天罗地网", str.chunked(2).toSet(), skipYear = false, skipDay = true)
        }

        // —— 元辰：以年支按阴阳男女取 ——
        ShenShaTables.YUAN[(if (male) "1" else "0") + yearBranch]?.let { str ->
            addCodes("元辰", str.chunked(2).toSet(), skipYear = true, skipDay = false)
        }

        // —— 学堂、词馆：以年柱纳音取长生、临官 ——
        listOf("学堂", "词馆", "正学堂", "正词馆").forEach { name ->
            val str = ShenShaTables.SOUND[name]?.get(yearSound)
            if (!str.isNullOrEmpty()) {
                addCodes(name, str.chunked(2).toSet(), skipYear = true, skipDay = false)
            }
        }

        // —— 日柱整柱类 ——
        val dayPillar = pillars[2].name
        if (dayPillar in baZhuan) add(2, "八专日")
        if (dayPillar in shiLing) add(2, "十灵日")
        if (dayPillar in guLuan) add(2, "孤鸾煞")
        if (dayPillar in kuiGang) add(2, "魁罡日")
        if (dayPillar in liuXiu) add(2, "六秀日")
        if (dayPillar in yinYangCuo) add(2, "阴差阳错")
        if (dayPillar in shiEDaBai) add(2, "十恶大败")
        if (dayPillar in jiuChou) add(2, "九丑日")

        // —— 金神：日柱、时柱见乙丑、己巳、癸酉 ——
        for (index in 2 until minOf(4, pillars.size)) {
            if (pillars[index].name in jinShen) add(index, "金神")
        }

        val season = when (monthBranch) {
            in listOf("寅", "卯", "辰") -> "春"
            in listOf("巳", "午", "未") -> "夏"
            in listOf("申", "酉", "戌") -> "秋"
            else -> "冬"
        }
        if (dayPillar == tianShe[season]) add(2, "天赦日")
        if (dayPillar == tianZhuan[season]) add(2, "天转日")
        if (dayPillar == diZhuan[season]) add(2, "地转日")
        if (dayPillar in siFei.getValue(season)) add(2, "四废日")

        // —— 童子煞：问真五条查法，只看日支、时支 ——
        val soundElement = elementOf(yearSound)
        val childBranches = (if (season == "春" || season == "秋") "寅子" else "卯未辰").toSet() +
            when (soundElement) {
                "金", "木" -> setOf("午", "卯")
                "水", "火" -> setOf("酉", "戌")
                "土" -> setOf("辰", "巳")
                else -> emptySet()
            }
        for (index in 2 until minOf(4, pillars.size)) {
            if (branches[index] in childBranches) add(index, "童子煞")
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

    // ===== 释义（问真站内文案） =====

    data class Desc(
        val comment: String,   // 问真精评
        val classic: String,   // 古决
        val rule: String,      // 查法
        val detail: String     // 详解
    )

    @Volatile
    private var descMap: Map<String, Desc>? = null

    /** Application context，仅用于首次取描述时懒加载 assets，避免拖慢冷启动 */
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 从 assets 载入问真神煞文案，应用启动时调用一次即可 */
    fun loadDescriptions(context: Context) {
        if (descMap != null) return
        runCatching {
            val text = context.assets.open("shensha_desc.json")
                .bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val map = LinkedHashMap<String, Desc>()
            root.keys().forEach { key ->
                val o = root.optJSONObject(key) ?: return@forEach
                map[key] = Desc(
                    comment = o.optString("comment").replace("\\n", "\n"),
                    classic = o.optString("classic").replace("\\n", "\n"),
                    rule = o.optString("rule").replace("\\n", "\n"),
                    detail = o.optString("detail").replace("\\n", "\n")
                )
            }
            descMap = map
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
        "学堂", "正学堂", "正词馆", "禄神", "金舆", "将星", "天医", "天赦日"
    )

    private val xiongSha = setOf(
        "羊刃", "飞刃", "血刃", "流霞", "灾煞", "劫煞", "亡神", "元辰", "空亡",
        "孤辰", "寡宿", "孤鸾煞", "红艳煞", "勾绞煞", "丧门", "吊客", "披麻",
        "天罗地网", "童子煞", "十恶大败", "八专日", "九丑日", "阴差阳错",
        "四废日", "天转日", "地转日", "魁罡日", "金神", "华盖"
    )

    private val categories = mapOf(
        "天乙贵人" to "贵人", "太极贵人" to "贵人", "天德贵人" to "贵人",
        "天德合" to "贵人", "月德贵人" to "贵人", "月德合" to "贵人",
        "德秀贵人" to "贵人", "福星贵人" to "贵人", "国印贵人" to "贵人",
        "天厨贵人" to "贵人", "天赦日" to "贵人",
        "文昌贵人" to "文星", "词馆" to "文星", "学堂" to "文星",
        "正学堂" to "文星", "正词馆" to "文星",
        "驿马" to "动星", "红鸾" to "动星", "天喜" to "动星", "桃花" to "动星",
        "将星" to "权星", "金舆" to "权星", "禄神" to "权星", "魁罡日" to "权星",
        "华盖" to "孤星", "孤辰" to "孤星", "寡宿" to "孤星", "孤鸾煞" to "孤星",
        "天医" to "疾厄", "血刃" to "疾厄", "灾煞" to "疾厄", "亡神" to "疾厄",
        "劫煞" to "疾厄", "羊刃" to "疾厄", "飞刃" to "疾厄", "流霞" to "疾厄",
        "红艳煞" to "动星", "空亡" to "刑煞", "天罗地网" to "刑煞",
        "勾绞煞" to "刑煞", "丧门" to "刑煞", "吊客" to "刑煞", "披麻" to "刑煞",
        "童子煞" to "刑煞", "十恶大败" to "刑煞", "八专日" to "刑煞",
        "九丑日" to "刑煞", "阴差阳错" to "刑煞", "四废日" to "刑煞",
        "天转日" to "刑煞", "地转日" to "刑煞", "元辰" to "刑煞",
        "金神" to "权星"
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
        "金神" to "主性刚气锐，宜制化得宜，忌逞强。"
    )
}