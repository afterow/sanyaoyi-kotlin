package com.afterow.sanyaoyi.utils

import com.tyme.sixtycycle.HeavenStem

/**
 * 人元司令（月令分日用事）计算。
 *
 * 排法（各家一致，仅天数表不同）：以出生日所在月支的「节」为起点，
 * 计算出生日距该节的天数，按该流派该月的藏干司令天数依次累加，
 * 落在哪一段即由哪个藏干司令。
 *
 * 天数表来源：网络考据《子平真诠》《渊海子平》《三命通会》《神峰通考》
 * 《星平会海》及万育吾各家「月令分日用事法诀」（见 README/说明）。
 * 为避免 7.2 / 16.5 这类小数误差，天数统一放大 10 倍存储（如 7.2 日 = 72）。
 *
 * 月支下标：0=子 1=丑 2=寅 3=卯 4=辰 5=巳 6=午 7=未 8=申 9=酉 10=戌 11=亥
 * 每段为 (天干序号 0=甲…9=癸, 天数×10)。
 */
object RenYuanCommander {

    /** 天干序号 -> 名称（0=甲…9=癸） */
    private val INDEX_STEM = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")

    /** 一段司令：天干 + 天数×10 */
    private data class Part(val stem: Int, val days10: Int)

    /** 子平真诠（tyme 默认；整数版通行表） */
    private val ZIPING = listOf(
        listOf(8 to 100, 9 to 200),            // 子：壬10 癸20
        listOf(9 to 90, 7 to 30, 5 to 180),    // 丑：癸9 辛3 己18
        listOf(4 to 70, 2 to 70, 0 to 160),    // 寅：戊7 丙7 甲16
        listOf(0 to 100, 1 to 200),            // 卯：甲10 乙20
        listOf(1 to 90, 9 to 30, 4 to 180),    // 辰：乙9 癸3 戊18
        listOf(4 to 50, 6 to 90, 2 to 160),    // 巳：戊5 庚9 丙16
        listOf(2 to 100, 5 to 90, 3 to 110),   // 午：丙10 己9 丁11
        listOf(3 to 90, 1 to 30, 5 to 180),    // 未：丁9 乙3 己18
        listOf(4 to 100, 8 to 30, 6 to 170),   // 申：戊10 壬3 庚17
        listOf(6 to 100, 7 to 200),            // 酉：庚10 辛20
        listOf(7 to 90, 3 to 30, 4 to 180),    // 戌：辛9 丁3 戊18
        listOf(4 to 70, 0 to 50, 8 to 180),    // 亥：戊7 甲5 壬18
    )

    /** 渊海子平（整数通行版；午月丙己丁各10，申月含己土余气） */
    private val YUANHAI = listOf(
        listOf(8 to 100, 9 to 200),            // 子：壬10 癸20
        listOf(9 to 90, 7 to 30, 5 to 180),    // 丑：癸9 辛3 己18
        listOf(4 to 70, 2 to 70, 0 to 160),    // 寅：戊7 丙7 甲16
        listOf(0 to 100, 1 to 200),            // 卯：甲10 乙20
        listOf(1 to 90, 9 to 30, 4 to 180),    // 辰：乙9 癸3 戊18
        listOf(4 to 50, 6 to 90, 2 to 160),    // 巳：戊5 庚9 丙16
        listOf(2 to 100, 5 to 100, 3 to 100),  // 午：丙10 己10 丁10
        listOf(3 to 90, 1 to 30, 5 to 180),    // 未：丁9 乙3 己18
        listOf(5 to 70, 4 to 30, 8 to 30, 6 to 170), // 申：己7 戊3 壬3 庚17
        listOf(6 to 100, 7 to 200),            // 酉：庚10 辛20
        listOf(7 to 90, 3 to 30, 4 to 180),    // 戌：辛9 丁3 戊18
        listOf(4 to 70, 0 to 50, 8 to 180),    // 亥：戊7 甲5 壬18
    )

    /** 三命通会（四正月份增设长生之气；寅月起己土） */
    private val SANMING = listOf(
        listOf(8 to 90, 7 to 30, 9 to 180),    // 子：壬9 辛3 癸18
        listOf(9 to 70, 7 to 50, 5 to 180),    // 丑：癸7 辛5 己18
        listOf(5 to 70, 2 to 50, 0 to 180),    // 寅：己7 丙5 甲18
        listOf(0 to 90, 9 to 30, 1 to 180),    // 卯：甲9 癸3 乙18
        listOf(1 to 90, 9 to 30, 4 to 180),    // 辰：乙9 癸3 戊18
        listOf(4 to 70, 6 to 50, 2 to 180),    // 巳：戊7 庚5 丙18
        listOf(2 to 90, 1 to 30, 3 to 180),    // 午：丙9 乙3 丁18
        listOf(3 to 70, 1 to 50, 5 to 180),    // 未：丁7 乙5 己18
        listOf(5 to 70, 4 to 30, 8 to 30, 6 to 170), // 申：己7 戊3 壬3 庚17
        listOf(6 to 70, 3 to 30, 7 to 200),    // 酉：庚7 丁3 辛20
        listOf(7 to 70, 3 to 50, 4 to 180),    // 戌：辛7 丁5 戊18
        listOf(4 to 70, 0 to 50, 8 to 180),    // 亥：戊7 甲5 壬18
    )

    /** 神峰通考 */
    private val SHENFENG = listOf(
        listOf(8 to 100, 9 to 220),            // 子：壬10 癸22
        listOf(9 to 90, 7 to 30, 5 to 180),    // 丑：癸9 辛3 己18
        listOf(4 to 70, 2 to 70, 0 to 160),    // 寅：戊7 丙7 甲16
        listOf(0 to 100, 1 to 200),            // 卯：甲10 乙20
        listOf(1 to 90, 9 to 30, 4 to 180),    // 辰：乙9 癸3 戊18
        listOf(4 to 70, 6 to 70, 2 to 160),    // 巳：戊7 庚7 丙16
        listOf(2 to 100, 5 to 70, 3 to 130),   // 午：丙10 己7 丁13
        listOf(3 to 90, 1 to 30, 5 to 180),    // 未：丁9 乙3 己18
        listOf(4 to 70, 8 to 70, 6 to 160),    // 申：戊7 壬7 庚16
        listOf(6 to 100, 7 to 200),            // 酉：庚10 辛20
        listOf(7 to 90, 3 to 30, 4 to 180),    // 戌：辛9 丁3 戊18
        listOf(4 to 70, 0 to 70, 8 to 160),    // 亥：戊7 甲7 壬16
    )

    /** 星平会海（用 7.2 / 16.5 小数，放大 10 倍） */
    private val XINGPING = listOf(
        listOf(8 to 103, 9 to 207),            // 子：壬10.3 癸20.7
        listOf(9 to 93, 7 to 31, 5 to 180),    // 丑：癸9.3 辛3.1 己18
        listOf(4 to 72, 2 to 72, 0 to 165),    // 寅：戊7.2 丙7.2 甲16.5
        listOf(0 to 103, 1 to 207),            // 卯：甲10.3 乙20.7
        listOf(1 to 93, 9 to 31, 4 to 186),    // 辰：乙9.3 癸3.1 戊18.6
        listOf(4 to 50, 6 to 90, 2 to 160),    // 巳：戊5 庚9 丙16
        listOf(2 to 100, 5 to 90, 3 to 110),   // 午：丙10 己9 丁11
        listOf(3 to 90, 1 to 20, 5 to 190),    // 未：丁9 乙2 己19
        listOf(5 to 70, 4 to 30, 8 to 30, 6 to 170), // 申：己7 戊3 壬3 庚17
        listOf(6 to 100, 7 to 200),            // 酉：庚10 辛20
        listOf(7 to 90, 3 to 30, 4 to 180),    // 戌：辛9 丁3 戊18
        listOf(4 to 72, 0 to 52, 8 to 186),    // 亥：戊7.2 甲5.2 壬18.6
    )

    /** 万育吾（四库月库气用阳干，午月略去己土） */
    private val WANYUWU = listOf(
        listOf(8 to 70, 9 to 230),             // 子：壬7 癸23
        listOf(9 to 70, 6 to 50, 5 to 180),    // 丑：癸7 庚5 己18
        listOf(5 to 50, 2 to 50, 0 to 200),    // 寅：己5 丙5 甲20
        listOf(0 to 70, 1 to 230),             // 卯：甲7 乙23
        listOf(1 to 70, 8 to 50, 4 to 180),    // 辰：乙7 壬5 戊18
        listOf(4 to 70, 6 to 50, 2 to 180),    // 巳：戊7 庚5 丙18
        listOf(2 to 70, 3 to 230),             // 午：丙7 丁23
        listOf(3 to 70, 0 to 50, 5 to 180),    // 未：丁7 甲5 己18
        listOf(5 to 50, 8 to 50, 6 to 200),    // 申：己5 壬5 庚20
        listOf(6 to 70, 7 to 230),             // 酉：庚7 辛23
        listOf(7 to 70, 2 to 50, 4 to 180),    // 戌：辛7 丙5 戊18
        listOf(4 to 50, 0 to 50, 8 to 200),    // 亥：戊5 甲5 壬20
    )

    private val TABLES = mapOf(
        "ziping" to ZIPING,
        "yuanhai" to YUANHAI,
        "sanming" to SANMING,
        "shenfeng" to SHENFENG,
        "xingping" to XINGPING,
        "wanyuwu" to WANYUWU,
    )

    /**
     * 计算人元司令天干。
     * @param branchIndex 月支下标（0=子…11=亥）
     * @param daysSinceJie 出生日距当月「节」的天数（立春/惊蛰…起算）
     * @param school 流派 value（见 PaipanPrefs.REN_YUAN）
     */
    fun commander(branchIndex: Int, daysSinceJie: Int, school: String): HeavenStem? {
        val table = (TABLES[school] ?: ZIPING).getOrNull(branchIndex) ?: return null
        // 天数从第 0 天起算：累加各段天数×10，定位出生日落在哪段
        val target = (daysSinceJie.coerceAtLeast(0) * 10).toLong()
        var acc = 0L
        var lastStem = table.lastOrNull()?.first
        for ((stem, days10) in table) {
            acc += days10
            if (target < acc) return HeavenStem.fromName(INDEX_STEM[stem])
            lastStem = stem
        }
        // 超出该月总天数：取本气（最后一段）
        return lastStem?.let { HeavenStem.fromName(INDEX_STEM[it]) }
    }

    /** 便于单测：返回该流派该月的原始分段（天干名 + 天数） */
    fun describe(branchIndex: Int, school: String): List<Pair<String, Double>> =
        (TABLES[school] ?: ZIPING).getOrNull(branchIndex)
            ?.map { INDEX_STEM[it.first] to it.second / 10.0 }
            ?: emptyList()

    // ---------------- 流派考据说明（供配置页弹窗展示） ----------------

    /** 地支 / 月支起算的「节」；下标与 TABLES 一致：0=子…11=亥 */
    private val BRANCH_NAMES = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val JIE_NAMES = arrayOf("大雪", "小寒", "立春", "惊蛰", "清明", "立夏", "芒种", "小暑", "立秋", "白露", "寒露", "立冬")

    /** 流派出处、起例、考据注记与逐字核对的古文原句 */
    data class SchoolDoc(
        val title: String,
        val source: String,
        val rule: String,
        val note: String,
        val classic: String,       // 古文原句（据公开典籍 electronic 版逐字核对）
        val classicSource: String, // 原句出处
    )

    /**
     * 流派考据说明。每派「起例」依其原书体例分别撰写，不共用一段套话。
     * 交叉核对来源：国学大师《正宗阴阳五行八字预知学·中级教材》「月令分日用事」章、
     * 易见阁《月令分日用事法诀版本汇编》、新浪博客黄景泓汇编、百度文库古籍汇编。
     */
    fun doc(school: String): SchoolDoc = when (school) {
        "ziping" -> SchoolDoc(
            title = "子平真诠",
            source = "清·沈孝瞻《子平真诠》月令人元司令表",
            rule = "沈孝瞻以月令为提纲，分日用事只按节后日数顺次累加：寅月立春后戊土7日、丙火7日、甲木16日，" +
                "落在何段即何干司令。此表为《子平真诠》通行本，与 tyme 库内置分日用事一致，故列为本 app 默认口径。",
            note = "通行整数表，与 tyme 库内置分日用事（SolarDay.getHideHeavenStemDay）一致，为本 app 默认流派。",
            classic = "八字用神，专求月令，以日干配月令地支，而生克不同，格局分焉。",
            classicSource = "《子平真诠·论用神》",
        )
        "yuanhai" -> SchoolDoc(
            title = "渊海子平",
            source = "宋·徐大升《渊海子平》月令分日用事诀",
            rule = "《渊海子平》以余气先司令、本气后司令为常法。本表取整数通行版：寅月戊7、丙7、甲16；" +
                "午月丙10、己10、丁10；申月另立己土余气7日，再戊3、壬3、庚17。按节后日数顺次累加，落在何段即何干司令。",
            note = "另有小数值传本（如寅月戊7.25、丙7.25、甲16.35）；本表取整数通行版。特点：午月丙己丁各10日、申月含己土余气。",
            classic = "立春念三丙火用，余日甲木旺提纲。惊蛰乙木未用事；春分乙未正相当。清明乙木十日管，后来八日癸水洋。",
            classicSource = "《渊海子平·论天干地支暗藏总诀》",
        )
        "sanming" -> SchoolDoc(
            title = "三命通会",
            source = "明·万民英《三命通会》卷十九「论人元司事」",
            rule = "万民英以支中所藏为人元、随四时消长分日用事，并于子、午、卯、酉四正月兼取一长生之气" +
                "（如子月于壬癸之间加辛金3日）。本表取汇编通行版，以节后日数顺次累加定位；原篇另有别本，详见下方考据。",
            note = "汇编通行表于子、午、卯、酉四正月各增一长生之气（子月壬9、辛3、癸18；寅月己7、丙5、甲18）；" +
                "《三命通会·论人元司事》原篇则作子月壬7、癸23、寅月戊5、丙5、甲20，与万育吾诀相近。本表取通行版，两说并存以供对照。",
            classic = "故支中所藏者主命，谓之人元，名为司事之神，以命术言之为月令。",
            classicSource = "《三命通会·论人元司事》",
        )
        "shenfeng" -> SchoolDoc(
            title = "神峰通考",
            source = "明·张楠《神峰通考》月令分日用事诀",
            rule = "张楠以月令权衡日主强弱，分日大体同子平真诠，但各段天数另作调整：巳月戊7、庚7、丙16，" +
                "申月戊7、壬7、庚16，亥月戊7、甲7、壬16。以节后日数顺次累加，落在何段即何干司令。",
            note = "与子平真诠的主要差异：申月作戊7、壬7、庚16（非戊10、壬3、庚17），亥月作戊7、甲7、壬16（非戊7、甲5、壬18）。",
            classic = "欲知贵贱，先观月令及提纲。",
            classicSource = "《神峰通考·继善篇》",
        )
        "xingping" -> SchoolDoc(
            title = "星平会海",
            source = "《星平会海》月令分日用事诀",
            rule = "《星平会海》细分节气深浅，原书用小数定司令日数：如寅月立春后戊7.23、丙7.23、甲16.54，" +
                "申月分己、戊、壬、庚四段。本表取一位小数近似，按节后日数顺次累加定位。",
            note = "原书多用小数（如寅月戊7.23、丙7.23、甲16.54，申月己7.23、戊3.1、壬3.1、庚17.57）；" +
                "本表取一位小数近似，申月为四段并含己土余气。",
            classic = "以日为主，年为本，月为提纲，时为辅佐。",
            classicSource = "《星平会海·论日为主》",
        )
        "wanyuwu" -> SchoolDoc(
            title = "万育吾",
            source = "明·万育吾（万民英）月令分日用事另诀",
            rule = "万育吾另诀：四库月之库气改用阳干（辰月取壬不取癸、戌月取丙不取丁、丑月取庚不取辛、未月取甲不取乙），" +
                "午月略去己土人元仅丙7、丁23，子月作壬7、癸23。节后起算与累加定位法同诸派。",
            note = "万育吾即《三命通会》作者万民英，此诀与《三命通会》原篇相近：四库月库气改用阳干、午月略去己土人元，" +
                "子月作壬7、癸23（非子平真诠之壬10、癸20）。",
            classic = "故支中所藏者主命，谓之人元，名为司事之神，以命术言之为月令。",
            classicSource = "《三命通会·论人元司事》（万育吾即万民英）",
        )
        else -> SchoolDoc(
            "子平真诠", "清·沈孝瞻《子平真诠》", "以节后日数顺次累加各藏干司令日数定位。", "默认流派。",
            "八字用神，专求月令，以日干配月令地支，而生克不同，格局分焉。", "《子平真诠·论用神》"
        )
    }

    private fun fmtDays(d: Double): String =
        if (d % 1.0 == 0.0) d.toInt().toString()
        else d.toString().trimEnd('0').trimEnd('.')

    /** 该流派十二个月分日表，每行形如「寅月 立春后  戊7  丙7  甲16」 */
    fun monthLines(school: String): List<String> = BRANCH_NAMES.indices.map { i ->
        val parts = describe(i, school)
        val body = parts.joinToString("  ") { (stem, days) -> "$stem${fmtDays(days)}" }
        "${BRANCH_NAMES[i]}月 ${JIE_NAMES[i]}后  $body"
    }
}
