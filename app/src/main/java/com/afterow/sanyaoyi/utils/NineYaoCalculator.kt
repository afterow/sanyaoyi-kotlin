package com.afterow.sanyaoyi.utils

/**
 * 三才八阵九爻排盘（陈抟《易数玄机》，见《三才八阵指迷录补注》）。
 *
 * 三个经卦（上/中/下 = 天/人/地）相叠成九爻，自下而上正对洛书九数：
 * 1 地(产)、2 风(运)、3 火(势)、4 泽(利)、5 人(主)、6 山(功)、7 水(时)、8 雷(威)、9 天(权)。
 *
 * 九数中奇数(1/3/5/7/9)为阳位、偶数(2/4/6/8)为阴位；爻的阴阳称「符」。
 * 阳符居阳位、阴符居阴位为「顺」（得某象），反之为「逆」（失某象）。
 * 第五爻为主爻（人、卜者）：主爻为阳可化解阴性逆爻（阴符居阳位），
 * 主爻为阴可化解阳性逆爻（阳符居阴位），被化解的逆爻标「可化」。
 *
 * 算法依据书中数例逐爻反推验证：例一「艮乾坎」、例二「坤兑坤」、
 * 例三报数「735→艮离巽」、例四「坤离乾」，顺逆与化解结果完全吻合。
 */
object NineYaoCalculator {

    /** 单个爻位的排盘结果 */
    data class Position(
        val number: Int,           // 洛书数 1..9
        val image: String,         // 地/风/火/泽/人/山/水/雷/天
        val meaning: String,       // 产/运/势/利/主/功/时/威/权
        val line: Int,             // 爻符：1 阳、0 阴
        val yangPosition: Boolean, // 爻位阴阳：奇数为阳位
        val favorable: Boolean,    // 是否顺
        val master: Boolean,       // 是否第五爻（主爻）
        val resolved: Boolean,     // 逆爻且被主爻化解
        val keBy: List<String> = emptyList() // 克此位的两位（九义名，按洛书数从小到大）
    ) {
        /**
         * 盘面结论文字版：主爻「刚·动/柔·和」，顺「得X」，逆「失X/失X可化」。
         * 供算法回归测试逐爻核对顺逆与化解；页面展示改用 [symbolText]（书中同款符号）。
         */
        fun resultText(): String = when {
            master -> if (line == 1) "刚·动" else "柔·和"
            favorable -> "得$meaning"
            resolved -> "失$meaning 可化"
            else -> "失$meaning"
        }

        /**
         * 书中同款符号：顺「○」、逆「╳」、逆而被主爻化解「⊕」；
         * 第五爻为主爻，按 APK 原盘显示阳「动」、阴「静」。
         */
        fun symbolText(): String = when {
            master -> if (line == 1) "动" else "静"
            favorable -> SYMBOL_SHUN
            resolved -> SYMBOL_HUA
            else -> SYMBOL_NI
        }

        /** 阳爻「━━━」、阴爻「━　━」 */
        fun lineText(): String = if (line == 1) "━━━" else "━　━"

        /** 位名，如「天九」 */
        fun label(): String = "$image$number"

        /**
         * 克此位的两位，如「权」为「运、利」，「威」为「产、势」；中宫主爻不受克，返回空串。
         * 只在顺爻（○）上批注，与书中「运、利克权，产、势克威」的写法一致。
         */
        fun keText(): String = keBy.joinToString("、")
    }

    /** 书中同款符号：顺、逆、可化（APK 中由 StringFog 加密的 ○ ╳ ⊕） */
    const val SYMBOL_SHUN = "○"
    const val SYMBOL_NI = "╳"
    const val SYMBOL_HUA = "⊕"

    /** 一条断语：结论名 + 由九爻状态实时计算的判词 */
    data class Reading(val key: String, val text: String) {
        /** 供 TextView 显示，如「天地：争一有成有破」 */
        fun display(): String = "$key：$text"
    }

    /** 完整九爻盘 */
    data class Chart(
        val codes: List<Int>,         // 上/中/下卦先天序 (1-8)
        val upper: GuaInfo,           // 上卦（天）
        val middle: GuaInfo,          // 中卦（人）
        val lower: GuaInfo,           // 下卦（地）
        val code: String,             // 三才卦序，如 "735"
        val arrayName: String,        // 门阵名，如「雷门阵」
        val positions: List<Position> // 自下而上 位1..位9
    ) {
        /**
         * 七项断语，全部由本盘九爻顺逆状态实时推算，不查任何静态表。
         * 规则取自《三才八阵指迷录补注》原书 512 卦，并按 APK「○╳⊕」算法还原：
         * - 天地(9,1)、风雷(8,2)、水火(7,3)、山泽(4,6)：两爻符号对决定合/逆/争/平/化 + 判词；
         * - 财运(1,4,7)、官运(9,6,3)：三位中顺爻「○」个数定大顺/多顺/多逆/大逆；
         * - 身运(2,8)：风、雷两位符号对定大顺/多顺/逆/不顺/大逆。
         */
        fun readings(): List<Reading> {
            fun sym(n: Int): String = positions[n - 1].symbolText()
            return listOf(
                Reading("天地", pairReading(sym(9), sym(1), PAIR_TIAN_DI)),
                Reading("财运", countReading(sym(1), sym(4), sym(7))),
                Reading("风雷", pairReading(sym(8), sym(2), PAIR_FENG_LEI)),
                Reading("身运", shenReading(sym(2), sym(8))),
                Reading("水火", pairReading(sym(7), sym(3), PAIR_SHUI_HUO)),
                Reading("官运", countReading(sym(9), sym(6), sym(3))),
                Reading("山泽", pairReading(sym(6), sym(4), PAIR_SHAN_ZE))
            )
        }
    }

    private data class Image(val name: String, val meaning: String)

    /** 洛书九位，自下而上（位1..位9）对应象与义 */
    private val IMAGES = listOf(
        Image("地", "产"), Image("风", "运"), Image("火", "势"),
        Image("泽", "利"), Image("人", "主"), Image("山", "功"),
        Image("水", "时"), Image("雷", "威"), Image("天", "权")
    )

    /** 上卦先天序 → 门阵名 */
    private val ARRAY_NAMES = listOf(
        "天门阵", "泽门阵", "火门阵", "雷门阵",
        "风门阵", "水门阵", "山门阵", "地门阵"
    )

    // ---- 断语规则：由原书 512 卦归纳、经 504 卦数据校验（多数一致） ----
    // 每项为一个「符号对 → 关系词 + 判词」表，顺序：顺顺、逆逆、顺逆、顺可化、可化可化。
    private data class PairRule(
        val bothShun: String, val bothNi: String,
        val shunNi: String, val shunHua: String, val bothHua: String
    )

    private val PAIR_TIAN_DI = PairRule(
        "合一诸事易成", "逆一诸事难成", "争一有成有破", "平一坏事变好", "化一无害"
    )
    private val PAIR_FENG_LEI = PairRule(
        "合一主有喜庆", "逆一防有灾殃", "争一有喜有忧", "平一逢凶化吉", "化一无害"
    )
    private val PAIR_SHUI_HUO = PairRule(
        "合一凡事多助", "逆一凡事多变", "争一有利有害", "平一绝处逢生", "化一无害"
    )
    private val PAIR_SHAN_ZE = PairRule(
        "合一名利双收", "逆一名利双失", "争一有得有失", "平一失而复得", "化一无害"
    )

    /**
     * 两爻符号对断语。a、b 为两位各自的符号（顺○/逆╳/可化⊕）。
     * 双顺看「合」、双逆看「逆」、顺逆混杂看「争」、顺配可化看「平」、双可化看「化」。
     */
    private fun pairReading(a: String, b: String, rule: PairRule): String = when {
        a == SYMBOL_SHUN && b == SYMBOL_SHUN -> rule.bothShun
        a == SYMBOL_NI && b == SYMBOL_NI -> rule.bothNi
        (a == SYMBOL_SHUN && b == SYMBOL_NI) || (a == SYMBOL_NI && b == SYMBOL_SHUN) -> rule.shunNi
        (a == SYMBOL_SHUN && b == SYMBOL_HUA) || (a == SYMBOL_HUA && b == SYMBOL_SHUN) -> rule.shunHua
        else -> rule.bothHua // 双可化，或逆配可化（理论不出现，归化一）
    }

    /** 财运/官运：统计三位中顺爻「○」个数 → 大顺/多顺/多逆/大逆 */
    private fun countReading(a: String, b: String, c: String): String {
        val shun = listOf(a, b, c).count { it == SYMBOL_SHUN }
        return when (shun) {
            3 -> "大顺"
            2 -> "多顺"
            1 -> "多逆"
            else -> "大逆"
        }
    }

    /** 身运：取风(2)、雷(8)两位符号对（与对宫同构，判词为身运专用） */
    private fun shenReading(ey: String, by: String): String = when {
        ey == SYMBOL_SHUN && by == SYMBOL_SHUN -> "大顺"
        ey == SYMBOL_NI && by == SYMBOL_NI -> "大逆"
        (ey == SYMBOL_SHUN && by == SYMBOL_HUA) || (ey == SYMBOL_HUA && by == SYMBOL_SHUN) -> "多顺"
        ey == SYMBOL_HUA && by == SYMBOL_HUA -> "不顺"
        (ey == SYMBOL_SHUN && by == SYMBOL_NI) || (ey == SYMBOL_NI && by == SYMBOL_SHUN) -> "逆"
        else -> "无害"
    }

    /**
     * 九位的相克：盘面按先天八卦方位排，外圈八位顺时针依次为
     * 权9 → 运2 → 时7 → 功6 → 产1 → 威8 → 势3 → 利4，
     * 每位都被环上左右相邻的两宫所克，中宫「主」为全盘之主、不受克。
     *
     * 书中例一正是这两条批注：「运、利克权」（权在环上邻运、利）、
     * 「产、势克威」（威邻产、势），故不查表、直接由环位算出。
     */
    private val KE_RING = listOf(9, 2, 7, 6, 1, 8, 3, 4)

    /** 克 [number] 位的两位九义名，按洛书数从小到大；中宫返回空 */
    fun keBy(number: Int): List<String> {
        if (number == 5) return emptyList()
        val i = KE_RING.indexOf(number)
        if (i < 0) return emptyList()
        val n = KE_RING.size
        val ring = listOf(KE_RING[(i + n - 1) % n], KE_RING[(i + 1) % n]).sorted()
        return ring.map { IMAGES[it - 1].meaning }
    }

    /**
     * 三才数（对八取余，0..7）归一到先天卦序 1..8。
     * 「以八除余数定卦」：余 1→乾…余 7→艮，整除(0)→坤(8)。
     */
    fun fromThreeTalent(n: Int): Int {
        val r = ((n % 8) + 8) % 8
        return if (r == 0) 8 else r
    }

    /**
     * 报数归一到先天卦序 1..8。
     * 文档：「报 123 即乾兑离，678 即坎艮坤；报数中有 9 减 8 得 1，有 0 减 8 得 2（以 0 当 10）」。
     */
    fun fromReport(n: Int): Int {
        val v = if (n == 0) 10 else n
        val r = ((v % 8) + 8) % 8
        return if (r == 0) 8 else r
    }

    /** 由三个报数起卦 */
    fun fromReports(numbers: List<Int>): Chart? =
        if (numbers.size == 3) chart(numbers.map(::fromReport)) else null

    /** 由三才数（天/人/地，0..7）起卦 */
    fun fromThreeTalents(numbers: List<Int>): Chart? =
        if (numbers.size == 3) chart(numbers.map(::fromThreeTalent)) else null

    /** 由三个先天卦序(1-8，上/中/下)生成九爻盘；非法输入返回 null */
    fun chart(codes: List<Int>): Chart? {
        if (codes.size != 3 || codes.any { it < 1 || it > 8 }) return null

        val upper = BAGUA_TABLE[codes[0] - 1]
        val middle = BAGUA_TABLE[codes[1] - 1]
        val lower = BAGUA_TABLE[codes[2] - 1]

        // 九爻自下而上 = 下卦三爻 + 中卦三爻 + 上卦三爻
        val lines = lower.lines + middle.lines + upper.lines // 下标 0..8 → 位1..位9
        val masterLine = lines[4] // 位5 主爻的阴阳

        val positions = IMAGES.mapIndexed { i, img ->
            val number = i + 1
            val line = lines[i]
            val yangPosition = number % 2 == 1
            val favorable = (line == 1 && yangPosition) || (line == 0 && !yangPosition)
            val master = number == 5
            // 主爻化解：阳主化阴性逆爻(阴符居阳位)，阴主化阳性逆爻(阳符居阴位)
            val resolved = !master && !favorable && (
                (masterLine == 1 && line == 0 && yangPosition) ||
                    (masterLine == 0 && line == 1 && !yangPosition)
                )
            Position(
                number, img.name, img.meaning, line, yangPosition, favorable, master, resolved,
                keBy(number)
            )
        }

        return Chart(
            codes = codes,
            upper = upper,
            middle = middle,
            lower = lower,
            code = codes.joinToString(""),
            arrayName = ARRAY_NAMES[codes[0] - 1],
            positions = positions
        )
    }
}
