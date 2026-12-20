package com.afterow.sanyaoyi.utils

import kotlin.random.Random

/**
 * 小成图排盘（传统象数排盘体系）。
 *
 * 只用古易象数，不涉五行生克、干支神煞。三步：起卦 → 装卦 → 解卦。
 *
 * 【起卦·天地数】一二三四五六七八 → 乾坤艮兑坎离震巽（此为天地数，非先天卦序！）。
 * 报四个数：前两个构成本卦（上/下），后两个构成之卦（上/下）。乾坤二卦重出，
 * 故 9 归乾、10 归坤。无动爻者以本卦作之卦（如「履之履」）。
 *
 * 【装卦·九宫】地盘为固定的后天八卦（洛书）：戴九履一、左三右七、二四为肩、六八为足。
 * 天盘八卦按阴阳层次装入九宫：
 *   四正宫（1/3/9/7）：本卦上→9、本卦下→1、之卦上→3、之卦下→7；
 *   四隅宫（4/2/8/6）：本互上→4、本互下→2、之互上→8、之互下→6；
 *   中宫（5）：归藏法求出。
 *
 * 【归藏·异阳同阴】两卦三爻相对，异者得阳(1)、同者得阴(0)，即逐爻异或。
 *   四正宫（本上/本下/之上/之下）归藏 → 中宫上卦；
 *   四隅宫（本互上/本互下/之互上/之互下）归藏 → 中宫下卦；
 *   上卦 + 下卦相重 = 中宫重卦（经典原例「复之明夷」中宫为山泽损）。
 *
 * 【解卦·阖辟往来】天盘在上、地盘居下，两两相重。八卦升降：乾震艮离升、坎坤巽兑降
 * （阳升唯坎降、阴降唯离升）。上降下升=阖(向心)、上升下降=辟(离心)、
 * 双升=往(外引)、双降=来(内引)。阴阳得配(一阴一阳)与失配(同阴同阳)定吉凶悔吝：
 *   阖：得配吉、失配凶；辟：得配害、失配利；往：得配亨、失配悔；来：得配贞、失配吝。
 *
 * 算法经经典原例「复之明夷 2726→中宫山泽损」验证吻合。
 */
object XiaoChengTuCalculator {

    /** 天地数序：1乾 2坤 3艮 4兑 5坎 6离 7震 8巽；9→乾、10→坤（乾坤重出） */
    private val TD_NAMES = listOf(
        "乾", "坤", "艮", "兑", "坎", "离", "震", "巽"
    )

    /**
     * 先天八卦序 → 天地数（按卦名对应）。下标 0..7 对应先天数 1..8。
     * 先天序：1乾 2兑 3离 4震 5巽 6坎 7艮 8坤；
     * 天地数：1乾 2坤 3艮 4兑 5坎 6离 7震 8巽。
     * 故映射为：乾1→1、兑2→4、离3→6、震4→7、巽5→8、坎6→5、艮7→3、坤8→2。
     */
    private val XIAN_TIAN_TO_TIAN_DI = listOf(1, 4, 6, 7, 8, 5, 3, 2)

    /** 由天地数取经卦信息（lines 下→上，1 阳 0 阴） */
    fun trigramOf(number: Int): GuaInfo {
        val n = ((number - 1) % 8 + 8) % 8  // 1→0 ... 8→7，9→0(乾)、10→1(坤)
        return BAGUA_TABLE.first { it.name == TD_NAMES[n] }
    }

    /** 天地数归一到 1..10（乾坤重出） */
    fun normalizeNumber(n: Int): Int = ((n - 1) % 10 + 10) % 10 + 1

    private val YANG_GUA = setOf("乾", "震", "坎", "艮")
    private val RISING_GUA = setOf("乾", "震", "艮", "离") // 阳升(乾震艮)+离独升

    /** 单个宫位的排盘结果 */
    data class Palace(
        val number: Int,          // 洛书宫数 1..9
        val position: String,     // 方位名：上中/下中/中左/中右/上左/上右/下左/下右/中宫
        val diPan: String?,       // 地盘卦名（中宫无地盘卦）
        val tianPan: GuaInfo,     // 天盘卦；中宫此处存四正归藏所得上卦
        val source: String,       // 来源标注：本上/本下/本互上…/归藏
        val relation: Relation?,  // 阖辟往来与吉凶（中宫为 null）
        val hexName: String? = null,   // 中宫六爻重卦名（如「山泽损」），仅中宫有值
        val hexLines: List<Int>? = null // 中宫六爻（下→上），仅中宫有值
    ) {
        /**
         * 竖排显示用的爻序：从上爻到初爻。
         *
         * [GuaInfo.lines] 与 [hexLines] 存的都是「下→上」（初爻在前），而屏幕是从上往下画，
         * 直接用原序会把整个卦上下颠倒——兑(110)会画成巽、震(100)会画成艮。
         */
        fun linesTopFirst(): List<Int> = (hexLines ?: tianPan.lines).asReversed()

        /** 中宫展示六爻重卦，其余宫展示天盘三爻（单行，上爻在前） */
        fun linesText(): String {
            return linesTopFirst().joinToString("") { if (it == 1) "━━━" else "━　━" }
        }
    }

    /** 阖辟往来判词 */
    data class Relation(
        val xiang: String,    // 阖/辟/往/来
        val pattern: String,  // 向心/离心/外引/内引
        val match: String,    // 得配/失配
        val result: String,   // 吉/凶/害/利/亨/悔/贞/吝
        val note: String      // 完整判词，如「阖·向心·阴阳得配为吉」
    )

    /** 完整小成图盘 */
    data class Chart(
        val numbers: List<Int>,        // 起卦的四个天地数
        val benName: String,           // 本卦名，如「乾为天」
        val zhiName: String,           // 之卦名，如「泽火革」
        val benLines: List<Int>,       // 本卦六爻（下→上）
        val zhiLines: List<Int>,       // 之卦六爻（下→上）
        val palaces: List<Palace>,     // 九宫，按洛书宫数 1..9
        val centerUpper: GuaInfo,      // 中宫上卦：四正宫（本上/本下/之上/之下）归藏所得
        val centerLower: GuaInfo,      // 中宫下卦：四隅宫（本互上/本互下/之互上/之互下）归藏所得
        val centerHexName: String,     // 中宫重卦名，如「山泽损」
        val centerLines: List<Int>     // 中宫六爻（下→上）
    ) {
        /** 按洛书宫数取宫位 */
        fun palace(number: Int): Palace? = palaces.firstOrNull { it.number == number }

        /** 兼容旧字段名：中宫上卦 */
        val centerGuiCang: GuaInfo get() = centerUpper
    }

    /** 八卦阴阳（用于阖辟往来的得配/失配判断） */
    private fun isYang(name: String): Boolean = name in YANG_GUA

    /** 八卦升降：阳升唯坎降，阴降唯离升 */
    private fun isRising(name: String): Boolean = name in RISING_GUA

    /**
     * 归藏：两卦三爻相对，异者得阳(1)、同者得阴(0) —— 逐爻异或。
     *口诀：「同阴异阳」，异属阴阳者得阳，同属阴阳者得阴。
     */
    fun guiCang(a: GuaInfo, b: GuaInfo): GuaInfo {
        val lines = a.lines.zip(b.lines).map { (x, y) -> if (x == y) 0 else 1 }
        return BAGUA_TABLE.first { it.lines == lines }
    }

    /** 六爻重卦的互卦：下互=2/3/4爻，上互=3/4/5爻（爻序从下往上 1..6） */
    fun huGua(lines: List<Int>): Pair<GuaInfo, GuaInfo> {
        val lower = listOf(lines[1], lines[2], lines[3])
        val upper = listOf(lines[2], lines[3], lines[4])
        return BAGUA_TABLE.first { it.lines == upper } to BAGUA_TABLE.first { it.lines == lower }
    }

    /** 由六爻（下→上）取通行卦名 */
    private fun hexagramName(lines: List<Int>): String =
        HexagramCatalog.find(lines)?.name ?: "未知卦"

    /** 阖辟往来：天盘卦在上，地盘卦在下 */
    fun relation(tianPan: GuaInfo, diPanName: String): Relation {
        val upRise = isRising(tianPan.name)
        val downRise = isRising(diPanName)
        val (xiang, pattern) = when {
            !upRise && downRise -> "阖" to "向心"
            upRise && !downRise -> "辟" to "离心"
            upRise && downRise -> "往" to "外引"
            else -> "来" to "内引"
        }
        val dePei = isYang(tianPan.name) != isYang(diPanName) // 一阴一阳为得配
        val match = if (dePei) "得配" else "失配"
        val result = when (xiang) {
            "阖" -> if (dePei) "吉" else "凶"
            "辟" -> if (dePei) "害" else "利"
            "往" -> if (dePei) "亨" else "悔"
            else -> if (dePei) "贞" else "吝"
        }
        return Relation(xiang, pattern, match, result, "$xiang·$pattern·阴阳${match}为$result")
    }

    /** 地盘后天八卦配九宫（洛书）：戴九履一、左三右七、二四为肩、六八为足 */
    private val DI_PAN = mapOf(
        1 to "坎", 2 to "坤", 3 to "震", 4 to "巽",
        6 to "乾", 7 to "兑", 8 to "艮", 9 to "离"
    )

    private val POSITION_NAMES = mapOf(
        1 to "下中", 2 to "上右", 3 to "中左", 4 to "上左", 5 to "中宫",
        6 to "下右", 7 to "中右", 8 to "下左", 9 to "上中"
    )

    /**
     * 由四个天地数起小成图盘。
     * @param numbers 四个数（1-10，乾坤重出），前两个本卦上/下，后两个之卦上/下
     */
    fun chart(numbers: List<Int>): Chart? {
        if (numbers.size != 4) return null
        val ns = numbers.map(::normalizeNumber)

        val benUpper = trigramOf(ns[0])
        val benLower = trigramOf(ns[1])
        val zhiUpper = trigramOf(ns[2])
        val zhiLower = trigramOf(ns[3])

        val benLines = benLower.lines + benUpper.lines
        val zhiLines = zhiLower.lines + zhiUpper.lines

        val (benHuUpper, benHuLower) = huGua(benLines)
        val (zhiHuUpper, zhiHuLower) = huGua(zhiLines)

        // 中宫归藏：四正宫归藏得上卦，四隅宫归藏得下卦，二者相重成中宫六爻重卦。
        // 四正宫 = 本上/本下/之上/之下；四隅宫 = 本互上/本互下/之互上/之互下。
        val centerUpper = guiCang(guiCang(benUpper, benLower), guiCang(zhiUpper, zhiLower))
        val centerLower = guiCang(guiCang(benHuUpper, benHuLower), guiCang(zhiHuUpper, zhiHuLower))
        val centerLines = centerLower.lines + centerUpper.lines
        val centerHexName = hexagramName(centerLines)

        fun palace(
            number: Int, tianPan: GuaInfo, source: String,
            hexName: String? = null, hexLines: List<Int>? = null
        ): Palace {
            val di = DI_PAN[number]
            return Palace(
                number = number,
                position = POSITION_NAMES[number] ?: "",
                diPan = di,
                tianPan = tianPan,
                source = source,
                relation = di?.let { relation(tianPan, it) },
                hexName = hexName,
                hexLines = hexLines
            )
        }

        val palaces = listOf(
            palace(9, benUpper, "本上"), palace(1, benLower, "本下"),
            palace(3, zhiUpper, "之上"), palace(7, zhiLower, "之下"),
            palace(4, benHuUpper, "本互上"), palace(2, benHuLower, "本互下"),
            palace(8, zhiHuUpper, "之互上"), palace(6, zhiHuLower, "之互下"),
            palace(5, centerUpper, "四正归藏上卦", centerHexName, centerLines)
        ).sortedBy { it.number }

        return Chart(
            numbers = ns,
            benName = hexagramName(benLines),
            zhiName = hexagramName(zhiLines),
            benLines = benLines,
            zhiLines = zhiLines,
            palaces = palaces,
            centerUpper = centerUpper,
            centerLower = centerLower,
            centerHexName = centerHexName,
            centerLines = centerLines
        )
    }

    /**
     * 旧的时间起卦（年月日时归一到天地数），仅保留兼容；页面四改用文档三才数时间起法
     * [fromDateTimeDoc]。
     */
    fun fromDateTime(year: Int, month: Int, day: Int, hour: Int): List<Int> = listOf(
        normalizeNumber(year), normalizeNumber(month),
        normalizeNumber(day), normalizeNumber(hour + 1) // 时辰加一，避免 0 时归零
    )

    /**
     * 文档时间起法（《易数玄机》三才数）：
     *   天成数 = 年干序 + 月数，人成数 = 5 + 性别(男1女2) + 生肖序，地成数 = 农历日 + 时辰序，
     *   各对 8 取余得三才数（天/人/地），再归一先天卦序，最后按三数转天地数展开成小成图四数。
     *
     * 与九爻时间起卦（TimeScheduleActivity）同源：都取 LunarUtils.getLunarData 的三才数，
     * 保证同一时刻九爻与小成图卦象一致。
     *
     * @param gender 问卜人性别，"男"/"女"，影响人成数；默认男
     * @return 四个天地数，可直接传给 [chart]
     */
    fun fromDateTimeDoc(
        year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int,
        gender: String = "男"
    ): List<Int> {
        val lunar = LunarUtils.getLunarData(year, month, day, hour, minute, second, gender)
        val jiuyaoCodes = lunar.numbers.map(NineYaoCalculator::fromThreeTalent)
        return fromXianTian3(jiuyaoCodes)!! // 三才数必为 3 个，归一后均在 1..8，不会为 null
    }

    /** 随机起卦：四个 1-10 天地数 */
    fun random(random: Random = Random.Default): List<Int> =
        List(4) { random.nextInt(10) + 1 }

    /**
     * 三数起法（先天数起卦）→ 小成图四天地数。
     *
     * 三数为先天卦序（1-8，上/中/下 = 本上/本下/动爻）：
     *   本卦上 = 第1数对应的卦，本卦下 = 第2数对应的卦；
     *   动爻 = 第3数（对 6 取余，余 0 当 6，即 ((n-1)%6)+1），从下往上数；
     *   之卦 = 本卦六爻在动爻位取反；
     *   四数 = [本上天地数, 本下天地数, 之上天地数, 之下天地数]。
     *
     * 与九爻「卦序 + 动爻」口径一致：前两数定本卦，第三数定动爻，
     * 不再用旧的「无动爻固定展开」（旧法把第三数当卦用，导致 352 被错排）。
     *
     * 例：先天 3,5,2 → 本卦上离下巽(火风鼎)、动爻2 → 之卦上离下艮(火山旅)
     *     → 四数 [6,8,6,3]，对应四正宫天盘「离离/巽艮」。
     *     先天 1,2,3 → 本卦上乾下兑(天泽履)、动爻3 → 之卦乾为天 → [1,4,1,1]；
     *     先天 3,2,6 → 本卦上离下兑(火泽睽)、动爻6 → 之卦上震下兑(雷泽归妹) → [6,4,7,4]。
     *
     * @param xianTian 三个先天数，范围 1-8
     * @return 四个天地数（1-8），可直接传给 [chart]；输入非法返回 null
     */
    fun fromXianTian3(xianTian: List<Int>): List<Int>? {
        if (xianTian.size != 3 || xianTian.any { it !in 1..8 }) return null

        // 前两数定本卦：先天序 1-8 直接对应 BAGUA_TABLE 下标 0-7
        val benUpper = BAGUA_TABLE[xianTian[0] - 1]
        val benLower = BAGUA_TABLE[xianTian[1] - 1]
        // 第三数定动爻：对 6 取余，余 0 当 6（1..8 → 1..6）
        val moving = ((xianTian[2] - 1) % 6) + 1

        // 本卦六爻（下→上）：下卦三爻 + 上卦三爻
        val benLines = benLower.lines + benUpper.lines
        // 之卦：动爻位取反
        val zhiLines = benLines.toMutableList().also { it[moving - 1] = 1 - it[moving - 1] }
        val zhiLower = findGua(zhiLines.take(3))!!
        val zhiUpper = findGua(zhiLines.drop(3))!!

        // 卦 → 天地数：用先天序号反查映射表（卦的 index 即先天序 1-8）
        fun toTianDi(g: GuaInfo) = XIAN_TIAN_TO_TIAN_DI[g.index - 1]
        return listOf(toTianDi(benUpper), toTianDi(benLower), toTianDi(zhiUpper), toTianDi(zhiLower))
    }

    /**
     * 报数起卦（原始报数）→ 小成图四天地数。
     *
     * 与 [fromXianTian3] 的区别仅在动爻来源：
     *   - 定卦仍用归一后的先天序（前两数 [NineYaoCalculator.fromReport] 归一，1-8）；
     *   - 动爻用**原始第三数**对 6 取余，而非归一后的卦序。
     *
     * 原因：报数可大于 8（如 20），归一后变 4，取余结果改变（20→4 动爻由 2 变 4），
     * 导致整盘错。梅花六爻以原始数减 6 取余定动爻，故动爻必须回退到原始报数。
     * 第三数 ≤8 时归一不改变其值，两种口径一致（如 352 仍是动爻 2）。
     *
     * 例：报数 1,1,20 → 归一 [1,1,4] 定本卦上乾下乾；动爻 = ((20-1)%6)+1 = 2
     *     → 之卦上乾下离 → 四数 [1,1,1,6]，九宫「乾乾乾/乾中离/乾乾巽」。
     *
     * @param rawNumbers 三个原始报数（可含 0，以 0 当 10）
     * @return 四个天地数（1-8），可直接传给 [chart]；输入非三个数返回 null
     */
    fun fromReportNumbers(rawNumbers: List<Int>): List<Int>? {
        if (rawNumbers.size != 3) return null
        // 定卦：前两数归一到先天序 1-8（0 当 10，对 8 取余）
        val benUpperCode = NineYaoCalculator.fromReport(rawNumbers[0])
        val benLowerCode = NineYaoCalculator.fromReport(rawNumbers[1])
        val benUpper = BAGUA_TABLE[benUpperCode - 1]
        val benLower = BAGUA_TABLE[benLowerCode - 1]
        // 动爻：用原始第三数对 6 取余（0 当 10），余 0 当 6
        val rawThird = if (rawNumbers[2] == 0) 10 else rawNumbers[2]
        val moving = ((rawThird - 1) % 6) + 1

        val benLines = benLower.lines + benUpper.lines
        val zhiLines = benLines.toMutableList().also { it[moving - 1] = 1 - it[moving - 1] }
        val zhiLower = findGua(zhiLines.take(3))!!
        val zhiUpper = findGua(zhiLines.drop(3))!!
        fun toTianDi(g: GuaInfo) = XIAN_TIAN_TO_TIAN_DI[g.index - 1]
        return listOf(toTianDi(benUpper), toTianDi(benLower), toTianDi(zhiUpper), toTianDi(zhiLower))
    }
}
