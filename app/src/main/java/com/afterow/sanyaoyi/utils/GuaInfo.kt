package com.afterow.sanyaoyi.utils

/**
 * 八卦信息：卦名、三爻阴阳（下→上，阳1阴0）、卦序（1-8）。
 *
 * 用类型安全的 data class 取代原先的 `List<Any>`，避免 `as Int` / `as String` 强转。
 */
data class GuaInfo(
    val name: String,
    val lines: List<Int>,
    val index: Int
)

/** 八卦基础数据：按卦序排列，供两个计算器共享（互卦算法差异由各自实现，不在此列） */
internal val BAGUA_TABLE: List<GuaInfo> = listOf(
    GuaInfo("乾", listOf(1, 1, 1), 1), // 乾三连：三个阳爻
    GuaInfo("兑", listOf(1, 1, 0), 2), // 兑上缺：上爻阴，中下阳
    GuaInfo("离", listOf(1, 0, 1), 3), // 离中虚：中爻阴，上下阳
    GuaInfo("震", listOf(1, 0, 0), 4), // 震仰盂：下爻阳，中上阴
    GuaInfo("巽", listOf(0, 1, 1), 5), // 巽下断：下爻阴，中上阳
    GuaInfo("坎", listOf(0, 1, 0), 6), // 坎中满：中爻阳，上下阴
    GuaInfo("艮", listOf(0, 0, 1), 7), // 艮覆碗：上爻阳，中下阴
    GuaInfo("坤", listOf(0, 0, 0), 8)  // 坤六断：三个阴爻
)

/** 按三爻阴阳查找卦；找不到返回 null */
internal fun findGua(lines: List<Int>): GuaInfo? = BAGUA_TABLE.firstOrNull { it.lines == lines }

/**
 * 六爻互卦（页面一、页面二共用统一口径）。
 *
 * 六爻按「变卦在下、本卦在上」拼装，从下往上为：变下、变中、变上、本下、本中、本上。
 * - 互本 = 上互（第 3/4/5 爻 → 索引 2/3/4）
 * - 互变 = 下互（第 2/3/4 爻 → 索引 1/2/3）
 *
 * 例：本卦坎(010)、变卦坤(000) → 六爻[0,0,0,0,1,0] → 互本艮(001)、互变坤(000)。
 * 任意三爻组合必对应八卦之一（2^3=8），故 findGua 不会失败。
 */
internal fun huGua(benLines: List<Int>, bianLines: List<Int>): Pair<GuaInfo, GuaInfo> {
    val six = bianLines + benLines
    val huBen = findGua(listOf(six[2], six[3], six[4]))!!
    val huBian = findGua(listOf(six[1], six[2], six[3]))!!
    return huBen to huBian
}
