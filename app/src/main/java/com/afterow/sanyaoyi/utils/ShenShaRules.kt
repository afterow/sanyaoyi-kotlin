package com.afterow.sanyaoyi.utils

/**
 * 神煞规则：除福星、红艳、流霞三项外均按局位公式推算，不再按 60 甲子逐柱列结果。
 *
 * 每条规则只描述「基准柱的哪个字 → 目标干或支」，落位规则由 `ShenSha` 统一处理：
 *  - 目标字是单字，干支不相重，判柱时干、支各比一次即可；
 *  - 三合局（驿马、将星、华盖、桃花、劫煞、灾煞、亡神、六厄、攀鞍）按局长生位加偏移推算；
 *  - 三会方（孤辰、寡宿）、年支神煞（红鸾、天喜、丧门、吊客、披麻、勾绞、病符、死符、暗金）按年支加减或分组推算；
 *  - 十干系（禄神、羊刃、飞刃、金舆、国印、天厨、文昌、天福、暗禄、禄九天）按十二长生、五合六合与官星推算；
 *  - 月支系（天德、天德合、月德、月德合、月空、德秀、血刃、雷霆）按三合局阳干、五合六合、天干相冲与孟仲季月推算；
 *  - 需按日、时两支相对位置或特定柱位落位的补判项（阴阳煞、截路空亡、官符煞、隔角、拱禄、拱贵、三奇、日德、日贵）
 *    由 `ShenSha` 直接计算；
 *  - 天乙贵人按《御定星历考原》「阳贵以甲加丑逆行、阴贵以甲加未顺行」排布，辰戌不临、戊寄甲；
 *  - 只剩 福星贵人、红艳煞、流霞 三项按十干列出，并非偷懒，而是古籍与数学两方面均无单一算式：
 *     1. 福星贵人：本为「文星贵 / 禄干福神」聚合煞。《五行精纪》阎东叟自注其由禄气（甲寅己未癸丑）、
 *        学堂（丙寅戊申）、藏印（乙丑壬辰）、天官即正官之禄（庚午丙子辛巳丁亥）多格拼成；
 *        仅五虎遁食神支就能算出 7 干（甲取子寅、癸取丑卯两解全中），但乙丙丁三项问真口径取的是
 *        拼合位而非纯遁食神（纯遁食神得乙亥、丙戌、丁酉，与问真乙丑卯、丙子寅、丁亥冲突），
 *        若强写成并集公式会多出甲酉、戊卯、壬午等误中位，只能按干保留问真口径。
 *     2. 红艳煞：古本落点本身分歧（《三命通会》作戊子、壬巳、乙午，今通行作戊辰、壬子，日本另有乙申本），
 *        说明是歌诀传抄的经验煞而非唯一公式所定；《三命通会》《神峰通考》《星学大成》均只载歌不载起例。
 *     3. 流霞：全库 2470 篇术数古籍仅《神峰通考》载 28 字歌诀，无一句起例注解；
 *        已穷举检验十二长生序、十神禄刃、飞刃、六合、五虎/五鼠遁、干支线性同余等模型均无法拟合。
 *
 * 与问真的口径一致性仍由 `ShenShaBulkTest`（2500 盘 × 每盘 60 柱）把关。
 */
internal object ShenShaRules {

    private const val STEMS = "甲乙丙丁戊己庚辛壬癸"
    private const val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"

    /** 有专长生的四阳干（戊寄丙，不给戊单列） */
    private const val YANG_STEMS = "甲丙庚壬"

    /** 规则的基准柱：确定被查的字（对应柱的天干或地支） */
    enum class Base {
        DAY_STEM, YEAR_STEM, MONTH_BRANCH, YEAR_BRANCH, DAY_BRANCH;

        fun keyOf(stems: List<String>, branches: List<String>): String = when (this) {
            DAY_STEM -> stems[2]
            YEAR_STEM -> stems[0]
            MONTH_BRANCH -> branches[1]
            YEAR_BRANCH -> branches[0]
            DAY_BRANCH -> branches[2]
        }
    }

    class Entry(val base: Base, val map: Map<String, Set<String>>)
    class Rule(val entries: List<Entry>)

    private fun b(index: Int): String = BRANCHES[((index % 12) + 12) % 12].toString()
    private fun bi(branch: String): Int = BRANCHES.indexOf(branch)
    private fun s(index: Int): String = STEMS[((index % 10) + 10) % 10].toString()
    private fun si(stem: String): Int = STEMS.indexOf(stem)

    /** 三合局长生位：申子辰在申、寅午戌在寅、巳酉丑在巳、亥卯未在亥 */
    private fun sanHe(branch: String): Int = when (branch) {
        "申", "子", "辰" -> 8
        "寅", "午", "戌" -> 2
        "巳", "酉", "丑" -> 5
        else -> 11
    }

    /** 三会方首支：亥子丑在亥、寅卯辰在寅、巳午未在巳、申酉戌在申 */
    private fun huiFang(branch: String): Int = when (branch) {
        "亥", "子", "丑" -> 11
        "寅", "卯", "辰" -> 2
        "巳", "午", "未" -> 5
        else -> 8
    }

    /** 十干长生位（阳干顺行、阴干逆行，故只需记长生一支） */
    private val changSheng = mapOf(
        "甲" to 11, "乙" to 6, "丙" to 2, "丁" to 9, "戊" to 2,
        "己" to 9, "庚" to 5, "辛" to 0, "壬" to 8, "癸" to 3
    )

    /** 日干十二长生的第 [step] 位：临官 3、帝旺 4 */
    private fun stemPosition(stem: String, step: Int): String {
        val start = changSheng.getValue(stem)
        val forward = stem in "甲丙戊庚壬"
        return b(start + if (forward) step else -step)
    }

    /** 食神：同阴阳的下一位（甲见丙、乙见丁……），用于天厨、文昌的推算 */
    private fun foodGod(stem: String): String = s(si(stem) + 2)

    /** 天干五合：甲己、乙庚、丙辛、丁壬、戊癸 */
    private fun heStem(stem: String): String = s(si(stem) + 5)

    /** 地支六合：子丑、寅亥、卯戌、辰酉、巳申、午未 */
    private fun heBranch(branch: String): String = b(1 - bi(branch))

    /** 干或支的「合」：天干取五合，地支取六合 */
    private fun he(target: String): String = if (target in STEMS) heStem(target) else heBranch(target)

    /** 三合局所化之阳干：寅午戌→丙、申子辰→壬、巳酉丑→庚、亥卯未→甲（即长生落在该局长生位上的阳干） */
    private fun juYang(branch: String): String {
        val pos = sanHe(branch)
        return YANG_STEMS.first { changSheng.getValue(it.toString()) == pos }.toString()
    }

    /**
     * 天干相冲（阴阳相制之冲）：甲乙丙丁在干序 0..3 进六位为庚辛壬癸，庚辛壬癸退六位还之。
     * 即甲庚、乙辛、丙壬、丁癸互冲（戊己居中无冲，调用处不涉及）。
     */
    private fun chongStem(stem: String): String {
        val i = si(stem)
        return s(if (i in 0..3) i + 6 else i - 6)
    }

    /**
     * 天乙贵人（《御定星历考原》）：阳贵「以甲加丑逆行」、阴贵「以甲加未顺行」，
     * 辰戌为魁罡、贵人不临，行至辰戌跳过；戊以助甲，与甲同得丑未。
     */
    private fun tianYi(stem: String): Set<String> {
        val steps = STEMS.replace("戊", "").indexOf(if (stem == "戊") '甲' else stem[0])
        return setOf(walk(1, -1, steps), walk(7, 1, steps))
    }

    /** 自 [start] 起按 [step] 方向行走 [count] 步，遇辰戌两辰跳过 */
    private fun walk(start: Int, step: Int, count: Int): String {
        var pos = start
        var n = 0
        while (n < count) {
            pos = ((pos + step) % 12 + 12) % 12
            if (BRANCHES[pos] != '辰' && BRANCHES[pos] != '戌') n++
        }
        return b(pos)
    }

    /**
     * 天德贵人，按孟仲季月分三类：
     *  - 孟月（寅巳申亥）：该月为某五行之长生，取该五行之阴干（寅→丁、巳→辛、申→癸、亥→乙）；
     *  - 仲月（子卯午酉）：月支顺行五位，落在四隅卦位（子→巳、卯→申、午→亥、酉→寅）；
     *  - 季月（辰未戌丑）：即三合局之阳干，与月德同（辰→壬、未→甲、戌→丙、丑→庚）。
     */
    private fun tianDe(branch: String): String {
        val i = bi(branch)
        return when (i % 3) {
            2 -> s(si(juYang(branch)) + 1)
            0 -> b(i + 5)
            else -> juYang(branch)
        }
    }

    /**
     * 德秀贵人，以月支三合局五行为准：
     *  - 德：局五行本身的阴阳两干（寅午戌火局，丙丁为德）；
     *  - 秀：合化为该五行的两干（甲己化土、乙庚化金、丙辛化水、丁壬化木、戊癸化火）；
     *  - 水土同宫：申子辰水局兼取土，戊己为德、甲己为秀。
     */
    private fun deXiu(branch: String): Set<String> {
        val ju = si(juYang(branch)) / 2          // 局五行：0 木、1 火、2 土、3 金、4 水
        val elements = if (ju == 4) listOf(ju, 2) else listOf(ju)
        return elements.flatMap { e ->
            val hua = (e + 3) % 5                // 合化为五行 e 的那组天干
            listOf(s(2 * e), s(2 * e + 1), s(hua), s(hua + 5))
        }.toSet()
    }

    /**
     * 血刃：阳支月（子寅辰午申戌）自丑起顺数——寅→丑、辰→寅、午→卯……子→午；
     * 阴支月（丑卯巳未酉亥）取对应阳支月所值之冲——卯→未、巳→申……丑→子。
     */
    private fun xueRen(branch: String): String {
        val i = bi(branch)
        val yang = i - (i and 1)
        val t = ((yang - 2) / 2 % 6 + 6) % 6 + 1
        return b(if (i % 2 == 0) t else t + 6)
    }

    /**
     * 文昌贵人：食神之禄。丙丁之食神戊己与自身同禄（火土同宫），禄归本家不取，
     * 改取再下一食神（庚辛）之禄，故丙→申、丁→酉。
     */
    private fun wenChang(stem: String): String {
        var st = foodGod(stem)
        if (stemPosition(st, 3) == stemPosition(stem, 3)) st = foodGod(st)
        return stemPosition(st, 3)
    }

    /**
     * 太极贵人，按日干五行取（《三命通会》以「造乎……终乎……」立说）：
     * 木→子午、火→卯酉、土→辰戌丑未（四库）、金→寅亥、水→巳申。
     */
    private fun taiJi(stem: String): Set<String> = when (si(stem) / 2) {
        0 -> setOf("子", "午")
        1 -> setOf("卯", "酉")
        2 -> setOf("辰", "戌", "丑", "未")
        3 -> setOf("寅", "亥")
        else -> setOf("巳", "申")
    }

    /**
     * 正官天干：克我之异阴阳干。阳干在 +7 位（甲见辛），阴干在 +5 位（乙见庚）。
     */
    private fun zhengGuan(stem: String): String {
        val i = si(stem)
        return s(i + (if (i % 2 == 0) 7 else 5))
    }

    /**
     * 截路空亡时支对（《三命通会·论空亡》口径）：
     * 五鼠遁五组起时干序号 0,2,4,6,8（甲己、乙庚、丙辛、丁壬、戊癸），
     * 前四组分别落在申酉、午未、辰巳、寅卯，即 (8 - 2 * 组号) 起两支；
     * 戊癸组因十二时中壬癸两见（子丑与戌亥），通会取末见的戌亥（组号 4 时从 10 起）。
     */
    fun jieLuBranches(dayStem: String): Set<String> {
        val group = si(dayStem) % 5
        val start = if (group == 4) 10 else 8 - 2 * group
        return setOf(b(start), b(start + 1))
    }

    /**
     * 暗金的煞（《三命通会·论暗金的煞》先天数四冲）：四仲支在巳、四孟支在酉、四季支在丑。
     */
    private fun anJin(branch: String): String = when (bi(branch) % 3) {
        0 -> b(5)    // 子卯午酉 → 巳（吟呻）
        2 -> b(9)    // 寅巳申亥 → 酉（破碎）
        else -> b(1) // 辰未戌丑 → 丑（白衣）
    }

    /** 纳音五行取长生位：金巳、木亥、水申、火寅、土申 */
    fun soundBirth(element: String): String = when (element) {
        "金" -> "巳"
        "木" -> "亥"
        "水" -> "申"
        "火" -> "寅"
        else -> "申"
    }

    /** 由 12 支逐支推算（单目标） */
    private fun byBranch(rule: (String) -> String): Map<String, Set<String>> =
        BRANCHES.map { c -> c.toString() to setOf(rule(c.toString())) }.toMap()

    /** 由 12 支逐支推算（多目标） */
    private fun byBranchSet(rule: (String) -> Set<String>): Map<String, Set<String>> =
        BRANCHES.map { c -> c.toString() to rule(c.toString()) }.toMap()

    /** 由 10 干逐干推算（单目标） */
    private fun byStem(rule: (String) -> String): Map<String, Set<String>> =
        STEMS.map { c -> c.toString() to setOf(rule(c.toString())) }.toMap()

    /** 由 10 干逐干推算（多目标） */
    private fun byStemSet(rule: (String) -> Set<String>): Map<String, Set<String>> =
        STEMS.map { c -> c.toString() to rule(c.toString()) }.toMap()

    /** 十干口诀映射：键 → 一至数个目标字（仅限上述三项无单一算式的神煞） */
    private fun literal(vararg pairs: Pair<String, String>): Map<String, Set<String>> =
        pairs.associate { (k, v) -> k to v.map { it.toString() }.toSet() }

    private fun multiBranches(map: Map<String, Set<String>>) =
        listOf(Entry(Base.YEAR_BRANCH, map), Entry(Base.DAY_BRANCH, map))

    private fun stemBoth(map: Map<String, Set<String>>) =
        listOf(Entry(Base.DAY_STEM, map), Entry(Base.YEAR_STEM, map))

    private fun month(map: Map<String, Set<String>>) = listOf(Entry(Base.MONTH_BRANCH, map))

    /** 三合类：年支、日支同查 */
    private val SAN_HE: Map<String, Rule> = mapOf(
        // 驿马为局长生之冲（长生 + 6）
        "驿马" to Rule(multiBranches(byBranch { b(sanHe(it) + 6) })),
        // 将星为局帝旺（长生 + 4）
        "将星" to Rule(multiBranches(byBranch { b(sanHe(it) + 4) })),
        // 华盖为局墓库（长生 + 8）
        "华盖" to Rule(multiBranches(byBranch { b(sanHe(it) + 8) })),
        // 桃花（咸池）为局沐浴（长生 + 1）
        "桃花" to Rule(multiBranches(byBranch { b(sanHe(it) + 1) })),
        // 劫煞为局绝地（长生 + 9）
        "劫煞" to Rule(multiBranches(byBranch { b(sanHe(it) + 9) })),
        // 灾煞为局胎位（长生 + 10），只以年支查
        "灾煞" to Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(sanHe(it) + 10) }))),
        // 亡神为局临官（长生 + 3）
        "亡神" to Rule(multiBranches(byBranch { b(sanHe(it) + 3) })),
        // 攀鞍：驿马（长生 + 6）后一辰，即长生 + 5（《三命通会·论驿马》「后一辰为攀鞍」）
        "攀鞍" to Rule(multiBranches(byBranch { b(sanHe(it) + 5) })),
        // 六厄：局死位（长生 + 7）
        "六厄" to Rule(multiBranches(byBranch { b(sanHe(it) + 7) }))
    )

    val RULES: Map<String, Rule> = buildMap {
        putAll(SAN_HE)

        // —— 三会方所起（年支查） ——
        put("孤辰", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(huiFang(it) + 3) }))))
        put("寡宿", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(huiFang(it) + 11) }))))

        // —— 年支顺逆所起 ——
        // 红鸾自卯起子年逆行；天喜为其对冲
        put("红鸾", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(3 - bi(it)) }))))
        put("天喜", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(3 - bi(it) + 6) }))))
        // 岁前诸神：丧门 +2、吊客 +10、披麻 +9
        put("丧门", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(bi(it) + 2) }))))
        put("吊客", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(bi(it) + 10) }))))
        put("披麻", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(bi(it) + 9) }))))
        // 勾绞：年支顺数三位
        put("勾绞煞", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(bi(it) + 3) }))))
        // 病符煞：太岁后一辰（年支逆一位）
        put("病符煞", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(bi(it) - 1) }))))
        // 死符煞：病符之对冲（年支 - 1 的六冲位，即年支 + 5；子年病符在亥、死符在巳）
        put("死符煞", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { b(bi(it) + 5) }))))
        // 暗金的煞：按四仲、四孟、四季三支分组取巳、酉、丑
        put("暗金的煞", Rule(listOf(Entry(Base.YEAR_BRANCH, byBranch { anJin(it) }))))

        // —— 月支推 ——
        // 天医为月支前一位
        put("天医", Rule(month(byBranch { b(bi(it) - 1) })))
        // 天德贵人：孟月取局五行阴干、仲月顺行五位、季月同月德
        put("天德贵人", Rule(month(byBranch { tianDe(it) })))
        // 天德合：天德之合（干取五合、支取六合）
        put("天德合", Rule(month(byBranch { he(tianDe(it)) })))
        // 月德贵人：三合局之阳干（寅午戌见丙、申子辰见壬、亥卯未见甲、巳酉丑见庚）
        put("月德贵人", Rule(month(byBranch { juYang(it) })))
        // 月德合：月德之五合（丙辛、壬丁、甲己、庚乙）
        put("月德合", Rule(month(byBranch { heStem(juYang(it)) })))
        // 德秀贵人：局五行为德、合化为局五行者为秀，水土同宫
        put("德秀贵人", Rule(month(byBranchSet { deXiu(it) })))
        // 月空：月德之冲（丙壬互易、甲庚互易），《三命通会》与《五行精纪》互换取之
        put("月空", Rule(month(byBranch { chongStem(juYang(it)) })))
        // 血刃：阳支月自丑顺数、阴支月取其冲
        put("血刃", Rule(month(byBranch { xueRen(it) })))
        // 雷霆煞：正月起子，顺行子寅辰午申戌六阳位，每两月进一位（《三命通会》「正七下加子」）
        put("雷霆煞", Rule(month(byBranch { b((bi(it) - 2) * 2) })))

        // —— 日干十二长生所起 ——
        put("禄神", Rule(listOf(Entry(Base.DAY_STEM, byStem { stemPosition(it, 3) }))))
        put("羊刃", Rule(listOf(Entry(Base.DAY_STEM, byStem { stemPosition(it, 4) }))))
        put("飞刃", Rule(listOf(Entry(Base.DAY_STEM, byStem { b(bi(stemPosition(it, 4)) + 6) }))))

        // —— 年干、日干同查的推算 ——
        // 天乙贵人：阳贵甲起丑逆行、阴贵甲起未顺行，辰戌不临
        put("天乙贵人", Rule(stemBoth(byStemSet { tianYi(it) })))
        // 太极贵人：按五行取（木子午、火卯酉、土四库、金寅亥、水巳申）
        put("太极贵人", Rule(stemBoth(byStemSet { taiJi(it) })))
        // 国印贵人：禄位顺行八辰
        put("国印贵人", Rule(stemBoth(byStem { b(bi(stemPosition(it, 3)) + 8) })))
        // 文昌贵人：食神之禄，火土同宫时再取下一食神
        put("文昌贵人", Rule(stemBoth(byStem { wenChang(it) })))
        // 天厨贵人：食神之禄（甲食丙、丙禄巳；丙食戊、戊禄巳……）
        put("天厨贵人", Rule(stemBoth(byStem { stemPosition(foodGod(it), 3) })))
        // 金舆：禄前二辰
        put("金舆", Rule(stemBoth(byStem { b(bi(stemPosition(it, 3)) + 2) })))
        // 天福贵人：正官之禄（甲官辛、辛禄在酉；乙官庚、庚禄在申……，见《三命通会·天福贵人》）
        put("天福贵人", Rule(stemBoth(byStem { stemPosition(zhengGuan(it), 3) })))
        // 暗禄（合禄）：禄支之六合（甲禄寅、寅亥合故见亥），不见禄而得禄之合
        put("暗禄", Rule(stemBoth(byStem { heBranch(stemPosition(it, 3)) })))
        // 禄九天：禄位后一辰（逆行一位，甲禄寅见丑），《三命铃》起例
        put("禄九天", Rule(stemBoth(byStem { b(bi(stemPosition(it, 3)) - 1) })))

        // —— 仅存的三项口诀映射：福星为古贵格拼盘，红艳古本互歧，流霞仅存歌诀（详见类注释） ——
        // 「六丙逢寅辛见鸡，癸临申上丁见未……甲乙见午庚见戌，戊己怕辰壬怕子」
        put("红艳煞", Rule(listOf(Entry(Base.DAY_STEM, literal(
            "甲" to "午", "乙" to "午", "丙" to "寅", "丁" to "未", "戊" to "辰",
            "己" to "辰", "庚" to "戌", "辛" to "酉", "壬" to "子", "癸" to "申"
        )))))
        // 「甲鸡乙犬丙羊加，丁是猴乡戊见蛇，己马庚龙辛逐兔，壬猪癸虎是流霞」
        put("流霞", Rule(listOf(Entry(Base.DAY_STEM, literal(
            "甲" to "酉", "乙" to "戌", "丙" to "未", "丁" to "申", "戊" to "巳",
            "己" to "午", "庚" to "辰", "辛" to "卯", "壬" to "亥", "癸" to "寅"
        )))))
        // 「甲丙相邀入虎乡，更游鼠穴最高强，戊猴己未丁宜亥，乙癸逢牛卯禄昌，庚赶马头辛到巳，壬骑龙背喜非常」
        put("福星贵人", Rule(stemBoth(literal(
            "甲" to "子寅", "乙" to "丑卯", "丙" to "子寅", "丁" to "亥", "戊" to "申",
            "己" to "未", "庚" to "午", "辛" to "巳", "壬" to "辰", "癸" to "丑卯"
        ))))
    }
}