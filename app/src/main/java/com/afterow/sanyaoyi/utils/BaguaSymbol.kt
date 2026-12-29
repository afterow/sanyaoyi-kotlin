package com.afterow.sanyaoyi.utils

/**
 * 三爻卦的字符表示。
 *
 * 本应用以三爻卦为基本单位（乾兑离震巽坎艮坤），传统符号即
 * `☰ ☱ ☲ ☳ ☴ ☵ ☶ ☷`；六爻重卦取「上卦 下卦」并列，如「水雷屯」= `☵ ☳`。
 *
 * 爻的约定与 [com.afterow.sanyaoyi.widgets.HexagramGlyphView] 一致：
 * 列表从下往上，`1` 为阳、其余为阴。纯函数，便于单测。
 */
object BaguaSymbol {

    /** 乾 兑 离 震 巽 坎 艮 坤（顺序固定，供首页装饰与查表） */
    private val SYMBOLS = listOf("☰", "☱", "☲", "☳", "☴", "☵", "☶", "☷")

    /** 与 [SYMBOLS] 一一对应的卦名 */
    private val NAMES = listOf("乾", "兑", "离", "震", "巽", "坎", "艮", "坤")

    /** 从下往上的三爻组合（阳1阴0）→ 符号索引 */
    private val INDEX = mapOf(
        "111" to 0, // 乾
        "110" to 1, // 兑
        "101" to 2, // 离
        "100" to 3, // 震
        "011" to 4, // 巽
        "010" to 5, // 坎
        "001" to 6, // 艮
        "000" to 7  // 坤
    )

    /** 首页装饰用的一行八卦：`☰ ☱ ☲ ☳ ☴ ☵ ☶ ☷` */
    val ALL: String = SYMBOLS.joinToString(" ")

    /** 仅卦符形态用的两行八卦徽记（2×4，字号放大后仍不贴边） */
    val GRID: String = SYMBOLS.chunked(4).joinToString("\n") { it.joinToString(" ") }

    /** 八卦五行（用于卦符上色）：乾兑金、离火、震巽木、坎水、艮坤土 */
    enum class Element(val label: String) {
        METAL("金"),
        FIRE("火"),
        WOOD("木"),
        WATER("水"),
        EARTH("土")
    }

    /** 三爻所属五行；不足三爻返回 null */
    fun element(lines: List<Int>): Element? = when (triName(lines)) {
        "乾", "兑" -> Element.METAL
        "离" -> Element.FIRE
        "震", "巽" -> Element.WOOD
        "坎" -> Element.WATER
        "艮", "坤" -> Element.EARTH
        else -> null
    }

    /** 单个卦符字符所属五行（供给整串符号逐字上色） */
    fun elementOf(symbol: Char): Element? {
        val index = SYMBOLS.indexOf(symbol.toString())
        if (index < 0) return null
        return when (NAMES[index]) {
            "乾", "兑" -> Element.METAL
            "离" -> Element.FIRE
            "震", "巽" -> Element.WOOD
            "坎" -> Element.WATER
            else -> Element.EARTH
        }
    }

    /** 单卦符号；不足三爻或含异常值时返回空串 */
    fun tri(lines: List<Int>): String {
        if (lines.size < 3) return ""
        val bits = lines.take(3).joinToString("") { if (it == 1) "1" else "0" }
        val index = INDEX[bits] ?: return ""
        return SYMBOLS[index]
    }

    /** 三爻卦名（乾/兑/…）；查不到返回空串 */
    fun triName(lines: List<Int>): String {
        if (lines.size < 3) return ""
        val bits = lines.take(3).joinToString("") { if (it == 1) "1" else "0" }
        val index = INDEX[bits] ?: return ""
        return NAMES[index]
    }

    /**
     * 重卦符号：六爻返回「上卦 下卦」（如 `☵ ☳`）；仅三爻时返回单卦符号；
     * 输入为空返回空串。分离符用普通空格，便于在任何字体下排版。
     */
    fun pair(lines: List<Int>): String {
        if (lines.isEmpty()) return ""
        if (lines.size < 6) return tri(lines)
        val lower = tri(lines.take(3))
        val upper = tri(lines.drop(3).take(3))
        if (lower.isEmpty() || upper.isEmpty()) return ""
        return "$upper $lower"
    }

    /** 重卦名（如「水雷屯」由调用方另有来源时可不使用）；这里给出上卦名+下卦名 */
    fun pairName(lines: List<Int>): String {
        if (lines.size < 6) return triName(lines)
        val lower = triName(lines.take(3))
        val upper = triName(lines.drop(3).take(3))
        if (lower.isEmpty() || upper.isEmpty()) return ""
        return "${upper}${lower}"
    }

    /**
     * 记录用的重卦符号。
     *
     * 三爻体系的记录只存三条爻（lines 长度 3），卦名却是六十四卦名（如「水雷屯」）；
     * 不足六爻时按卦名补出六爻再出符号，否则只会显出半个卦。
     */
    fun pairOfRecord(lines: List<Int>, hexagramName: String): String {
        val six = if (lines.size >= 6) lines else HexagramCatalog.findByName(hexagramName)?.lines.orEmpty()
        return pair(six)
    }
}
