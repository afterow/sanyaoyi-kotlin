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
