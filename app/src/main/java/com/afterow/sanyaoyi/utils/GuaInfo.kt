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
    GuaInfo("乾", listOf(1, 1, 1), 1), // 三个阳爻
    GuaInfo("兑", listOf(0, 1, 1), 2), // 下阴中阳上阳
    GuaInfo("离", listOf(1, 0, 1), 3), // 下阳中阴上阳
    GuaInfo("震", listOf(0, 0, 1), 4), // 下中阴，上阳
    GuaInfo("巽", listOf(1, 1, 0), 5), // 下中阳，上阴
    GuaInfo("坎", listOf(0, 1, 0), 6), // 下阴中阳上阴
    GuaInfo("艮", listOf(1, 0, 0), 7), // 下阳中阴上阴
    GuaInfo("坤", listOf(0, 0, 0), 8)  // 三个阴爻
)

/** 按三爻阴阳查找卦；找不到返回 null */
internal fun findGua(lines: List<Int>): GuaInfo? = BAGUA_TABLE.firstOrNull { it.lines == lines }
