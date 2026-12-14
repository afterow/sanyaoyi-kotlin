package com.afterow.sanyaoyi.utils

/**
 * 原局干支关系：复刻问真「基本排盘」在神煞之后展示的三行——
 * 原局天干、原局地支、原局整柱。
 *
 * 只分析原局四柱（年月日时）内部的关系，不涉及大运/流年。
 * 判定采用通行命理规则，命名与问真一致（如「子巳暗合」「寅巳相刑」「戊子盖头」）。
 */
object GanZhiRelation {

    private val STEMS = charArrayOf('甲', '乙', '丙', '丁', '戊', '己', '庚', '辛', '壬', '癸')
    private val BRANCHES = charArrayOf('子', '丑', '寅', '卯', '辰', '巳', '午', '未', '申', '酉', '戌', '亥')

    // 五行：0木 1火 2土 3金 4水
    private val STEM_ELEMENT = intArrayOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4)
    private val BRANCH_ELEMENT = intArrayOf(4, 2, 0, 0, 2, 1, 1, 2, 3, 3, 2, 4)

    /** 天干五合：甲己化土、乙庚化金、丙辛化水、丁壬化木、戊癸化火 */
    private val STEM_COMBINE = mapOf(
        '甲' to Pair('己', "土"), '己' to Pair('甲', "土"),
        '乙' to Pair('庚', "金"), '庚' to Pair('乙', "金"),
        '丙' to Pair('辛', "水"), '辛' to Pair('丙', "水"),
        '丁' to Pair('壬', "木"), '壬' to Pair('丁', "木"),
        '戊' to Pair('癸', "火"), '癸' to Pair('戊', "火")
    )
    /** 天干四冲（双向） */
    private val STEM_CLASH = setOf("甲庚", "庚甲", "乙辛", "辛乙", "丙壬", "壬丙", "丁癸", "癸丁")

    /** 地支六合 */
    private val BRANCH_COMBINE = mapOf(
        '子' to '丑', '丑' to '子', '寅' to '亥', '亥' to '寅',
        '卯' to '戌', '戌' to '卯', '辰' to '酉', '酉' to '辰',
        '巳' to '申', '申' to '巳', '午' to '未', '未' to '午'
    )
    /** 地支六冲 */
    private val BRANCH_CLASH = mapOf(
        '子' to '午', '午' to '子', '丑' to '未', '未' to '丑',
        '寅' to '申', '申' to '寅', '卯' to '酉', '酉' to '卯',
        '辰' to '戌', '戌' to '辰', '巳' to '亥', '亥' to '巳'
    )
    /** 地支六害（相害）：子未、丑午、寅巳、卯辰、申亥、酉戌 */
    private val BRANCH_HARM = mapOf(
        '子' to '未', '未' to '子', '丑' to '午', '午' to '丑',
        '寅' to '巳', '巳' to '寅', '卯' to '辰', '辰' to '卯',
        '申' to '亥', '亥' to '申', '酉' to '戌', '戌' to '酉'
    )
    /** 关系名称按地支序号规范化（小的在前），与问真一致（如「寅巳」而非「巳寅」） */
    private fun normBranch(a: Char, b: Char): String =
        if (BRANCHES.indexOf(a) <= BRANCHES.indexOf(b)) "$a$b" else "$b$a"
    /** 地支相刑：无礼之刑(子卯)、恃势之刑(寅巳申)、无恩之刑(丑未戌)、自刑(辰午酉亥) */
    private val BRANCH_PUNISH = setOf(
        "子卯", "卯子", "寅巳", "巳寅", "巳申", "申巳", "寅申", "申寅",
        "丑未", "未丑", "未戌", "戌未", "丑戌", "戌丑",
        "辰辰", "午午", "酉酉", "亥亥"
    )
    /** 地支暗合（藏干相合，问真列的 9 组） */
    private val BRANCH_SECRET = listOf(
        "卯申", "午亥", "丑寅", "寅未", "子戌", "子辰", "巳酉", "寅午", "子巳"
    ).flatMap { listOf(it, it.reversed()) }.toSet()
    /** 三合局（按地支集合判定，名称按问真顺序） */
    private val TRIPLES = listOf(
        Pair(listOf('申', '子', '辰'), "申子辰三合水局"),
        Pair(listOf('寅', '午', '戌'), "寅午戌三合火局"),
        Pair(listOf('巳', '酉', '丑'), "巳酉丑三合金局"),
        Pair(listOf('亥', '卯', '未'), "亥卯未三合木局")
    )
    /** 半合（三合局中相邻两支，问真命名如「申子半合水局」） */
    private val HALF_TRIPLES = listOf(
        "申子" to "申子半合水局", "子辰" to "子辰半合水局",
        "寅午" to "寅午半合火局", "午戌" to "午戌半合火局",
        "巳酉" to "巳酉半合金局", "酉丑" to "酉丑半合金局",
        "亥卯" to "亥卯半合木局", "卯未" to "卯未半合木局"
    ).flatMap { (k, v) -> listOf(k to v, k.reversed() to v) }.toMap()

    data class Result(
        val stems: List<String>,
        val branches: List<String>,
        val pillars: List<String>
    )

    /**
     * @param cycles 原局四柱（六十甲子），至少年/月/日/时四柱
     */
    fun calculate(cycles: List<String>): Result {
        val stems = cycles.map { it[0] }
        val branches = cycles.map { it[1] }

        // —— 原局天干：五合 / 冲 / 克，两两组合 ——
        val stemSet = LinkedHashSet<String>()
        for (i in stems.indices) {
            for (j in i + 1 until stems.size) {
                val a = stems[i]
                val b = stems[j]
                STEM_COMBINE[a]?.let { (partner, el) ->
                    if (partner == b) stemSet.add("${a}${b}合化${el}")
                }
                val pair = "$a$b"
                if (pair in STEM_CLASH) stemSet.add("${a}${b}相冲")
                // 相克：五行相克为 index+2（木0克土2、土2克水4、水4克火1、火1克金3、金3克木0）
                val ea = STEM_ELEMENT[STEMS.indexOf(a)]
                val eb = STEM_ELEMENT[STEMS.indexOf(b)]
                if ((ea + 2) % 5 == eb || (eb + 2) % 5 == ea) stemSet.add("${a}${b}相克")
            }
        }

        // —— 原局地支：三合 / 半合 / 六合 / 暗合 / 冲 / 刑 / 害 ——
        val branchSet = LinkedHashSet<String>()
        // 三合局：四柱中同时出现三支
        val present = branches.toSet()
        for ((members, name) in TRIPLES) {
            if (members.all { it in present }) branchSet.add(name)
        }
        for (i in branches.indices) {
            for (j in i + 1 until branches.size) {
                val a = branches[i]
                val b = branches[j]
                val pair = normBranch(a, b)
                // 半合与六合不重叠；按规范化顺序取名
                HALF_TRIPLES[pair]?.let { branchSet.add(it) }
                if (BRANCH_COMBINE[a] == b) branchSet.add("${pair}六合")
                if (pair in BRANCH_SECRET) branchSet.add("${pair}暗合")
                if (BRANCH_CLASH[a] == b) branchSet.add("${pair}相冲")
                if (pair in BRANCH_PUNISH) branchSet.add("${pair}相刑")
                if (BRANCH_HARM[a] == b) branchSet.add("${pair}相害")
            }
        }

        // —— 原局整柱：盖头（干克支）/ 截脚（支克干），按问真先盖头后截脚分组 ——
        val geTou = LinkedHashSet<String>()
        val jieJiao = LinkedHashSet<String>()
        for (cycle in cycles) {
            val s = cycle[0]
            val b = cycle[1]
            val es = STEM_ELEMENT[STEMS.indexOf(s)]
            val eb = BRANCH_ELEMENT[BRANCHES.indexOf(b)]
            if ((es + 2) % 5 == eb) geTou.add("${cycle}盖头")       // 干克支
            if ((eb + 2) % 5 == es) jieJiao.add("${cycle}截脚")     // 支克干
        }
        val pillarSet = geTou + jieJiao

        return Result(
            stemSet.toList().ifEmpty { listOf("无") },
            branchSet.toList().ifEmpty { listOf("无") },
            pillarSet.toList().ifEmpty { listOf("无") }
        )
    }
}
