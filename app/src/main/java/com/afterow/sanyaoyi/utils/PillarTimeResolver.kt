package com.afterow.sanyaoyi.utils

import com.tyme.sixtycycle.SixtyCycle
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * 四柱反推公历时间：给定年/月/日/时四柱干支，找到离锚点年份最近的一个合法公历时刻。
 * 用于时间选择器「四柱」模式——用户滚动四柱干支后反推出对应的公历出生时间。
 */
object PillarTimeResolver {

    /** 时柱地支 index → 该时辰的整点起始小时（子=0:00, 丑=1:00, 寅=3:00, 卯=5:00 ...） */
    fun hourStart(branchIndex: Int): Int = if (branchIndex == 0) 0 else branchIndex * 2 - 1

    /**
     * @param yearPillar 年柱（如「丙午」）
     * @param monthPillar 月柱（如「庚子」）
     * @param dayPillar 日柱（如「壬戌」）
     * @param hourPillar 时柱（如「癸卯」）
     * @param anchorYear 锚点年份，优先返回离它最近的匹配
     * @return 反推出的公历时间；无解返回 null
     */
    fun resolve(
        yearPillar: String,
        monthPillar: String,
        dayPillar: String,
        hourPillar: String,
        anchorYear: Int
    ): LocalDateTime? {
        val hourBranch = runCatching { SixtyCycle(hourPillar).earthBranch.index }.getOrNull() ?: return null
        val hh = hourStart(hourBranch)
        // 就近搜索：先锚点年，再±1、±2 ...（每年 ±1 月柱不会跨，日柱 60 天一轮必在范围内命中）
        for (dist in 0..90) {
            val years = if (dist == 0) listOf(anchorYear) else listOf(anchorYear - dist, anchorYear + dist)
            for (y in years) {
                if (y !in 1900..2100) continue
                // 年柱：取年中(6/15)避开立春前后换年
                val yp = pillarAt(y, 6, 15, 12, 1).year.name
                if (yp != yearPillar) continue
                for (m in 1..12) {
                    // 月柱：取月中以避开节气交接，且与日无关
                    val mp = pillarAt(y, m, 15, hh, 1).month.name
                    if (mp != monthPillar) continue
                    val dim = YearMonth.of(y, m).lengthOfMonth()
                    for (d in 1..dim) {
                        val ec = pillarAt(y, m, d, hh, 1)
                        if (ec.day.name == dayPillar && ec.hour.name == hourPillar) {
                            return LocalDateTime.of(y, m, d, hh, 0)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun pillarAt(y: Int, m: Int, d: Int, h: Int, minute: Int) =
        com.tyme.solar.SolarTime.fromYmdHms(y, m, d, h, minute, 0).lunarHour.eightChar
}
