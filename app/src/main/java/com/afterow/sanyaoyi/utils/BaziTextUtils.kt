package com.afterow.sanyaoyi.utils

/**
 * 八字排盘中的纯文本转换：十神简称、地支五行、生肖、星座。
 *
 * 这些函数不依赖 Activity / Context，从 BaziActivity 中提取以降低其体积。
 */
object BaziTextUtils {

    /** 十神全称 → 单字简称 */
    fun tenStarShort(name: String): String = when (name) {
        "比肩" -> "比"; "劫财" -> "劫"; "食神" -> "食"; "伤官" -> "伤"
        "偏财" -> "才"; "正财" -> "财"; "七杀" -> "杀"; "正官" -> "官"
        "偏印" -> "枭"; "正印" -> "印"; else -> ""
    }

    /** 地支 → 五行 */
    fun branchElement(branch: String): String = when (branch) {
        "寅", "卯" -> "木"
        "巳", "午" -> "火"
        "申", "酉" -> "金"
        "亥", "子" -> "水"
        else -> "土"
    }

    /** 地支 → 生肖 */
    fun zodiacOf(branch: String): String = when (branch) {
        "子" -> "鼠"; "丑" -> "牛"; "寅" -> "虎"; "卯" -> "兔"
        "辰" -> "龙"; "巳" -> "蛇"; "午" -> "马"; "未" -> "羊"
        "申" -> "猴"; "酉" -> "鸡"; "戌" -> "狗"; else -> "猪"
    }

    /** 公历月日 → 星座 */
    fun constellationOf(month: Int, day: Int): String {
        val boundaries = listOf(
            1 to 20, 2 to 19, 3 to 21, 4 to 20, 5 to 21, 6 to 22,
            7 to 23, 8 to 23, 9 to 23, 10 to 24, 11 to 23, 12 to 22
        )
        val names = listOf(
            "水瓶座", "双鱼座", "白羊座", "金牛座", "双子座", "巨蟹座",
            "狮子座", "处女座", "天秤座", "天蝎座", "射手座", "摩羯座"
        )
        val index = boundaries.indexOfFirst { (m, d) -> month == m && day < d }
        return if (index >= 0) names[index] else "摩羯座"
    }
}
