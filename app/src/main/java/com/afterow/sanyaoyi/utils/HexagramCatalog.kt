package com.afterow.sanyaoyi.utils

/**
 * 六十四卦基础数据：由八卦两两相叠而来，卦名沿用《易经》通行名。
 */
object HexagramCatalog {

    /**
     * 八卦。
     * @param bits 三爻阴阳，从下往上，1 为阳、0 为阴
     */
    data class Trigram(
        val name: String,
        val nature: String,
        val bits: List<Int>
    )

    data class Hexagram(
        val name: String,
        val upper: Trigram,
        val lower: Trigram
    ) {
        /** 六爻阴阳，从下往上 */
        val lines: List<Int> get() = lower.bits + upper.bits
    }

    // 八卦爻象（下→上，阳1阴0）须与 GuaInfo.BAGUA_TABLE 一致，传统定式：
    // 乾三连111、兑上缺110、离中虚101、震仰盂100、巽下断011、坎中满010、艮覆碗001、坤六断000。
    // 旧表曾把兑↔巽、震↔艮两两标反，导致记录详情页的互卦/错卦/综卦虽名对、爻图全错，此处校正。
    val trigrams: List<Trigram> = listOf(
        Trigram("乾", "天", listOf(1, 1, 1)),
        Trigram("兑", "泽", listOf(1, 1, 0)),
        Trigram("离", "火", listOf(1, 0, 1)),
        Trigram("震", "雷", listOf(1, 0, 0)),
        Trigram("巽", "风", listOf(0, 1, 1)),
        Trigram("坎", "水", listOf(0, 1, 0)),
        Trigram("艮", "山", listOf(0, 0, 1)),
        Trigram("坤", "地", listOf(0, 0, 0))
    )

    // 行是上卦，列是下卦，顺序与 trigrams 一致
    private val names: List<List<String>> = listOf(
        listOf("乾为天", "天泽履", "天火同人", "天雷无妄", "天风姤", "天水讼", "天山遁", "天地否"),
        listOf("泽天夬", "兑为泽", "泽火革", "泽雷随", "泽风大过", "泽水困", "泽山咸", "泽地萃"),
        listOf("火天大有", "火泽睽", "离为火", "火雷噬嗑", "火风鼎", "火水未济", "火山旅", "火地晋"),
        listOf("雷天大壮", "雷泽归妹", "雷火丰", "震为雷", "雷风恒", "雷水解", "雷山小过", "雷地豫"),
        listOf("风天小畜", "风泽中孚", "风火家人", "风雷益", "巽为风", "风水涣", "风山渐", "风地观"),
        listOf("水天需", "水泽节", "水火既济", "水雷屯", "水风井", "坎为水", "水山蹇", "水地比"),
        listOf("山天大畜", "山泽损", "山火贲", "山雷颐", "山风蛊", "山水蒙", "艮为山", "山地剥"),
        listOf("地天泰", "地泽临", "地火明夷", "地雷复", "地风升", "地水师", "地山谦", "坤为地")
    )

    /** 六十四卦，按上卦、下卦顺序排列 */
    val all: List<Hexagram> = buildList {
        for (upper in trigrams.indices) {
            for (lower in trigrams.indices) {
                add(Hexagram(names[upper][lower], trigrams[upper], trigrams[lower]))
            }
        }
    }

    /** 按卦名查找 */
    /** 按三爻阴阳（从下往上）查找八卦 */
    /** 八卦的按爻位查表索引：列表滚动与表格刷新时每次都是 O(1) */
    private val trigramByBits: Map<List<Int>, Trigram> by lazy { trigrams.associateBy { it.bits } }

    /** 八卦的按名查表索引 */
    private val trigramByNameMap: Map<String, Trigram> by lazy { trigrams.associateBy { it.name } }

    /** 六十四卦的按名查表索引 */
    private val hexagramByNameMap: Map<String, Hexagram> by lazy { all.associateBy { it.name } }

    fun trigramOf(bits: List<Int>): Trigram? = trigramByBits[bits]

    /** 按卦名查找八卦 */
    fun trigramByName(name: String): Trigram? = trigramByNameMap[name]

    fun findByName(name: String): Hexagram? = hexagramByNameMap[name]

    /**
     * 按八卦序号（1-8，乾兑离震巽坎艮坤）取重卦名，供三爻排盘直接查表。
     * 序号越界返回空串，与旧矩阵越界时报错的行为区分开，由调用方判断。
     */
    fun nameOf(upperIndex: Int, lowerIndex: Int): String {
        if (upperIndex !in 1..8 || lowerIndex !in 1..8) return ""
        return all[(upperIndex - 1) * 8 + (lowerIndex - 1)].name
    }

    /** 由六爻阴阳（从下往上）查找卦名 */
    fun find(lines: List<Int>): Hexagram? {
        if (lines.size != 6) return null
        val lowerBits = lines.take(3)
        val upperBits = lines.drop(3)
        val upper = trigramByBits[upperBits] ?: return null
        val lower = trigramByBits[lowerBits] ?: return null
        val index = trigrams.indexOf(upper) to trigrams.indexOf(lower)
        return Hexagram(names[index.first][index.second], upper, lower)
    }
}