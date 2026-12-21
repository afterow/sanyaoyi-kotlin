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

/**
 * 八卦基础数据：卦序 1-8 依次为乾兑离震巽坎艮坤。
 *
 * 由 [HexagramCatalog.trigrams] 派生，不再单独存一份爻象——历史上这里和卦名表各存一份，
 * 曾出现兑↔巽、震↔艮标反而卦名正确、爻图全错的情况。
 */
internal val BAGUA_TABLE: List<GuaInfo> = HexagramCatalog.trigrams.mapIndexed { i, trigram ->
    GuaInfo(trigram.name, trigram.bits, i + 1)
}

/** 按三爻阴阳查找卦；找不到返回 null */
internal fun findGua(lines: List<Int>): GuaInfo? = BAGUA_TABLE.firstOrNull { it.lines == lines }

/** 三爻必对应八卦之一（2^3=8）；传入非三爻时给出可读错误，而不是 NPE */
internal fun guaOfLines(lines: List<Int>): GuaInfo =
    findGua(lines) ?: error("三爻组合无法对应八卦：$lines")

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
    val huBen = guaOfLines(listOf(six[2], six[3], six[4]))
    val huBian = guaOfLines(listOf(six[1], six[2], six[3]))
    return huBen to huBian
}
