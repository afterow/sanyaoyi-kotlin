package com.afterow.sanyaoyi.paipan

import com.afterow.sanyaoyi.utils.GuaInfo
import com.afterow.sanyaoyi.utils.HexagramCatalog
import com.afterow.sanyaoyi.utils.NineYaoCalculator
import com.afterow.sanyaoyi.utils.XiaoChengTuCalculator
import com.afterow.sanyaoyi.utils.guaOfLines

/** 演算行的语气：普通、加粗结论、弱化说明 */
enum class Tone { NORMAL, STRONG, FAINT }

/** 一行演算 */
data class DemoLine(val text: String, val tone: Tone = Tone.NORMAL)

/** 一步：步骤名、小标题、演算行、一句话提示 */
data class DemoStep(
    val name: String,
    val title: String,
    val lines: List<DemoLine>,
    val tip: String
)

/** 三爻页数据：三爻 → 本、之、互本、互变 → 十二宫 */
data class SanData(
    val lines: List<Int>,
    val moving: Int,
    val bianLines: List<Int>,
    val six: List<Int>,
    val ben: GuaInfo,
    val bian: GuaInfo,
    val huBen: GuaInfo,
    val huBian: GuaInfo,
    /** 地支 → 该宫六十四卦全名，顺序子..亥 */
    val gongFull: List<String>
)

/** 小成图页数据：四天地数、两卦六爻、九宫盘 */
data class XiaoData(
    val numbers: List<Int>,
    val benUpper: GuaInfo,
    val benLower: GuaInfo,
    val zhiUpper: GuaInfo,
    val zhiLower: GuaInfo,
    val benLines: List<Int>,
    val zhiLines: List<Int>,
    val moving6: Int,
    val chart: XiaoChengTuCalculator.Chart
)

/** 一个体系的完整演示数据 */
data class PaipanDemo(
    val system: Int,
    val x: List<Int>,
    val steps: List<DemoStep>,
    val san: SanData? = null,
    val jiu: NineYaoCalculator.Chart? = null,
    val xiao: XiaoData? = null
)

/**
 * 排盘过程示意的内容构建：数字怎么来、每一步怎么算，全部按 App 内同一套算法生成。
 *
 * 三个体系的取数与页内排盘用的完全一致：
 * - 三爻：三数奇偶定三爻，第三数减一除三取余再加一，定动爻；
 * - 九爻：三数直接作三才先天卦序；
 * - 小成图：前三数（本上/本下）与第三数定出的动爻拼六爻，再折成天地数起四数小成图。
 */
object PaipanDemoBuilder {

    const val SYSTEM_SAN = 0
    const val SYSTEM_JIU = 1
    const val SYSTEM_XIAO = 2

    val SYSTEM_TITLES = arrayOf("三爻起卦", "九爻成盘", "小成图起卦")
    val SYSTEM_SUBTITLES = arrayOf("十二宫", "成盘", "九宫")

    private val ZHI = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

    /** 先天卦序 → 天地数（乾1 兑4 离6 震7 巽8 坎5 艮3 坤2） */
    private val XIAN_TIAN_TO_TIAN_DI = intArrayOf(1, 4, 6, 7, 8, 5, 3, 2)

    fun nature(gua: GuaInfo): String = HexagramCatalog.trigrams[gua.index - 1].nature

    /** 卦名带象，如「乾（天）」 */
    fun guaText(gua: GuaInfo): String = "${gua.name}（${nature(gua)}）"

    /** 八卦简称：四字名取末二字、三字名取末一字 */
    fun shortName(full: String): String = if (full.length >= 4) full.takeLast(2) else full.takeLast(1)

    fun build(system: Int, x1: Int, x2: Int, x3: Int): PaipanDemo = when (system) {
        SYSTEM_JIU -> buildJiu(x1, x2, x3)
        SYSTEM_XIAO -> buildXiao(x1, x2, x3)
        else -> buildSan(x1, x2, x3)
    }

    // region 三爻

    private fun buildSan(x1: Int, x2: Int, x3: Int): PaipanDemo {
        val lines = listOf(x1 % 2, x2 % 2, x3 % 2)
        val rem3 = (x3 - 1) % 3          // 第三数减一，除三取余
        val moving = rem3 + 1             // 余数 0/1/2 对应第三/初/二爻
        val bianLines = lines.toMutableList().also { it[moving - 1] = 1 - it[moving - 1] }
        val ben = guaOfLines(lines)
        val bian = guaOfLines(bianLines)
        val six = bianLines + lines
        val huBen = guaOfLines(listOf(six[2], six[3], six[4]))
        val huBian = guaOfLines(listOf(six[1], six[2], six[3]))

        // 十二宫：四卦两两相叠（上卦在前），顺序子..亥，与 GuaCalculator 一致
        val pairs = listOf(
            bian to huBian,   // 子 之·之互
            ben to huBen,     // 丑 本·本互
            bian to huBen,    // 寅 之·本互
            huBian to huBen,  // 卯 之互·本互
            bian to ben,      // 辰 之·本
            huBian to ben,    // 巳 之互·本
            huBen to ben,     // 午 本互·本
            huBian to bian,   // 未 之互·之
            huBen to bian,    // 申 本互·之
            ben to bian,      // 酉 本·之
            huBen to huBian,  // 戌 本互·之互
            ben to huBian     // 亥 本·之互
        )
        val gongFull = pairs.map { (upper, lower) -> HexagramCatalog.nameOf(upper.index, lower.index) }

        val san = SanData(lines, moving, bianLines, six, ben, bian, huBen, huBian, gongFull)
        val bitsText = lines.joinToString("")

        val step0 = DemoStep(
            name = "报数",
            title = "三数定三爻",
            lines = listOf(
                DemoLine("取数　第一数 $x1　第二数 $x2　第三数 $x3"),
                DemoLine("判定　奇数 → 阳（记 1）　偶数 → 阴（记 0）"),
                DemoLine("第一数 $x1（${oddEven(x1)}）→ 初爻 ${lines[0]}"),
                DemoLine("第二数 $x2（${oddEven(x2)}）→ 二爻 ${lines[1]}"),
                DemoLine("第三数 $x3（${oddEven(x3)}）→ 三爻 ${lines[2]}"),
                DemoLine("三爻自下而上 ${lines.joinToString("·")} → ${guaText(ben)}", Tone.STRONG),
                DemoLine("动爻另算　（$x3 − 1）除 3 余 $rem3，$rem3 + 1 = $moving → 第 $moving 爻", Tone.STRONG)
            ),
            tip = "三爻不取卦序，只看奇偶：奇数为阳、偶数为阴，自下而上成三爻。第三数一数两用——既定第三爻，又定动爻位。"
        )

        val step1 = DemoStep(
            name = "成卦",
            title = "三爻成本卦",
            lines = listOf(
                DemoLine("三爻　初 ${lines[0]}　二 ${lines[1]}　三 ${lines[2]} → $bitsText", Tone.STRONG),
                DemoLine("画法　初爻在下、三爻在上；阳爻连一段，阴爻断两段"),
                DemoLine("八卦对照　乾 111　兑 110　离 101　震 100"),
                DemoLine("　　　　　巽 011　坎 010　艮 001　坤 000"),
                DemoLine("本例 $bitsText 落 ${guaText(ben)}", Tone.STRONG),
                DemoLine("2³ = 8　三爻穷尽八卦，故三爻只成一卦，不涉六爻", Tone.FAINT)
            ),
            tip = "一卦三爻，自下而上画：阳爻连成一画，阴爻断成两画。三爻组合共 2³ = 8 种，正好是八卦。"
        )

        val step2 = DemoStep(
            name = "动爻",
            title = "动爻取变卦",
            lines = listOf(
                DemoLine("公式　动爻 =（第三数 − 1）除 3 的余数 + 1"),
                DemoLine("代入　（$x3 − 1）÷ 3 余 $rem3，$rem3 + 1 = $moving → 第 $moving 爻", Tone.STRONG),
                DemoLine("余数对照　余 1 取初爻　余 2 取二爻　余 0 取第三爻"),
                DemoLine("翻爻　第 $moving 爻：${lines[moving - 1]} 取反 → ${bianLines[moving - 1]}", Tone.STRONG),
                DemoLine("变卦　${bianLines.joinToString("·")} → ${guaText(bian)}", Tone.STRONG),
                DemoLine("本卦 ${ben.name}（$bitsText）　之　${bian.name}（${bianLines.joinToString("")}）"),
                DemoLine("动爻只翻一位；三爻只有三位，所以三爻之变必在初、二、三之中", Tone.FAINT)
            ),
            tip = "动爻位由第三数定：第三数减一，除以三取余数，再加一。余 0 落在第三爻，所以三数 3、6、9 都动第三爻。该位阴阳取反得变卦——本卦讲当下，变卦讲所之。"
        )

        val step3 = DemoStep(
            name = "互卦",
            title = "互本 · 互变",
            lines = listOf(
                DemoLine("拼六爻　变在下 1·2·3 位 ${bianLines.joinToString("")}　本在上 4·5·6 位 ${lines.joinToString("")}"),
                DemoLine("六爻实列　自下而上 ${six.joinToString("")}"),
                DemoLine("互本 ← 取第 3、4、5 爻　${six[2]}${six[3]}${six[4]} → ${guaText(huBen)}", Tone.STRONG),
                DemoLine("互变 ← 取第 2、3、4 爻　${six[1]}${six[2]}${six[3]} → ${guaText(huBian)}", Tone.STRONG),
                DemoLine("四下本上，是本之两卦共用的一条拼法；十二宫全靠这四个卦推出", Tone.FAINT)
            ),
            tip = "变卦放下、本卦放上，拼成六爻（编号 1–6 自下而上），取中间四爻得两互：3·4·5 爻为互本，2·3·4 爻为互变。"
        )

        val gongLines = ArrayList<DemoLine>()
        gongLines += DemoLine("定则　上卦 + 下卦相叠成六十四卦，四字名取末二字、三字名取末一字")
        pairs.forEachIndexed { i, (upper, lower) ->
            val full = gongFull[i]
            gongLines += DemoLine("${ZHI[i]}宫 ← ${upper.name}·${lower.name}　$full → ${shortName(full)}")
        }
        gongLines += DemoLine(
            "中央　本 ${ben.name}　之 ${bian.name}　互本 ${huBen.name}　互变 ${huBian.name}",
            Tone.STRONG
        )
        val step4 = DemoStep(
            name = "十二宫",
            title = "十二宫成盘",
            lines = gongLines,
            tip = "四卦（本、之、互本、互变）两两相叠成六十四卦，取卦名末一二字落十二宫：四字名取末二字，三字名取末一字。"
        )

        return PaipanDemo(
            system = SYSTEM_SAN,
            x = listOf(x1, x2, x3),
            steps = listOf(step0, step1, step2, step3, step4),
            san = san
        )
    }

    private fun oddEven(n: Int) = if (n % 2 == 1) "奇" else "偶"

    // endregion

    // region 九爻

    private val YAO_POS = listOf("下中", "上右", "中左", "上左", "中宫", "下右", "中右", "下左", "上中")
    private val NINE_IMAGE = listOf("地", "风", "火", "泽", "人", "山", "水", "雷", "天")

    private fun buildJiu(x1: Int, x2: Int, x3: Int): PaipanDemo {
        val chart = NineYaoCalculator.chart(listOf(x1, x2, x3))
            ?: NineYaoCalculator.chart(listOf(1, 1, 1))!!

        val step0 = DemoStep(
            name = "三数",
            title = "三数定三经卦",
            lines = listOf(
                DemoLine("天（上卦）← 第一数 $x1 → ${guaText(chart.upper)}", Tone.STRONG),
                DemoLine("人（中卦）← 第二数 $x2 → ${guaText(chart.middle)}", Tone.STRONG),
                DemoLine("地（下卦）← 第三数 $x3 → ${guaText(chart.lower)}", Tone.STRONG),
                DemoLine("三才：天地人各三爻，3 × 3 = 9 爻", Tone.FAINT)
            ),
            tip = "同一个卦换个看法：上卦配天、中卦配人、下卦配地，三卦相叠就是九爻盘。"
        )

        val step1 = DemoStep(
            name = "叠爻",
            title = "三卦叠九爻",
            lines = listOf(
                DemoLine("地 ${chart.lower.name}（${chart.lower.lines.joinToString("")}）→ 位 1 2 3"),
                DemoLine("人 ${chart.middle.name}（${chart.middle.lines.joinToString("")}）→ 位 4 5 6"),
                DemoLine("天 ${chart.upper.name}（${chart.upper.lines.joinToString("")}）→ 位 7 8 9"),
                DemoLine("九爻实列　自下而上 ${chart.positions.joinToString("") { it.line.toString() }}", Tone.STRONG),
                DemoLine("位序固定：下卦永远在下，天卦永远在上", Tone.FAINT)
            ),
            tip = "地卦居下三位（1·2·3），人卦居中三位（4·5·6），天卦居上三位（7·8·9）。九爻自下而上编号，位序即洛书九数。"
        )

        val step2Lines = ArrayList<DemoLine>()
        step2Lines += DemoLine("洛书配象　1 地（产）　2 风（运）　3 火（势）")
        step2Lines += DemoLine("　　　　　4 泽（利）　5 人（主）　6 山（功）")
        step2Lines += DemoLine("　　　　　7 水（时）　8 雷（威）　9 天（权）")
        step2Lines += DemoLine(
            "本盘　" + chart.positions.joinToString("　") { "${it.number}${it.image}（${it.meaning}）" },
            Tone.STRONG
        )
        step2Lines += DemoLine("象名固定，变的只是各位上落的是阳爻还是阴爻", Tone.FAINT)
        val step2 = DemoStep(
            name = "配象",
            title = "洛书配象",
            lines = step2Lines,
            tip = "九爻对洛书九数，一爻一象：1 地（产）、2 风（运）、3 火（势）、4 泽（利）、5 人（主）、6 山（功）、7 水（时）、8 雷（威）、9 天（权）。"
        )

        val shun = chart.positions.filter { it.favorable && !it.master }.map { it.number }
        val ni = chart.positions.filter { !it.favorable && !it.master && !it.resolved }.map { it.number }
        val hua = chart.positions.filter { it.resolved }.map { it.number }
        val master = chart.positions[4]
        val step3Lines = ArrayList<DemoLine>()
        ni.take(2).forEach { n ->
            val p = chart.positions[n - 1]
            step3Lines += DemoLine("位 $n　${if (p.line == 1) "阳符" else "阴符"}居${if (n % 2 == 1) "阳位" else "阴位"} → 逆")
        }
        if (ni.isEmpty()) step3Lines += DemoLine("本次无逆爻")
        step3Lines += DemoLine(
            "位 5 主爻（人主）：${if (master.line == 1) "阳符 → 动" else "阴符 → 静"}",
            Tone.STRONG
        )
        step3Lines += DemoLine("顺 ○：共 ${shun.size} 处${if (shun.isEmpty()) "" else "（${shun.joinToString("、")}）"}")
        step3Lines += DemoLine("逆 ╳：共 ${ni.size} 处${if (ni.isEmpty()) "" else "（${ni.joinToString("、")}）"}")
        step3Lines += DemoLine("主爻化解 ⊕：共 ${hua.size} 处${if (hua.isEmpty()) "（本次无）" else "（${hua.joinToString("、")}）"}")
        step3Lines += DemoLine(
            "判定：阳爻落奇位、阴爻落偶位 = 顺；" +
                if (master.line == 1) "主爻为阳，可化阴符居阳位之逆" else "主爻为阴，可化阳符居阴位之逆",
            Tone.FAINT
        )
        val step3 = DemoStep(
            name = "顺逆",
            title = "定顺逆 · 主爻",
            lines = step3Lines,
            tip = "奇数位为阳位、偶数位为阴位。阳爻居阳位、阴爻居阴位为顺 ○，反之为逆 ╳；第五爻为主爻，可化解逆爻，记 ⊕。"
        )

        // 九宫：把九爻按洛书方位落成「利4 权9 运2 / 势3 主5 时7 / 威8 产1 功6」
        val step4Lines = ArrayList<DemoLine>()
        step4Lines += DemoLine("方位　上南下北 · 左东右西，洛书戴九履一、左三右七")
        step4Lines += DemoLine("上排　利4（泽）　权9（天）　运2（风）")
        step4Lines += DemoLine("中排　势3（火）　主5（人）　时7（水）")
        step4Lines += DemoLine("下排　威8（雷）　产1（地）　功6（山）")
        step4Lines += DemoLine("本盘　${chart.arrayName} · 三才卦序 ${chart.code}", Tone.STRONG)
        step4Lines += DemoLine(
            "顺 ○ ${shun.size} 处 · 逆 ╳ ${ni.size} 处 · 可化 ⊕ ${hua.size} 处 · 主爻 ${if (master.line == 1) "动" else "静"}",
            Tone.STRONG
        )
        step4Lines += DemoLine("中宫主爻统九位，外环八位两两相对，成九宫定局", Tone.FAINT)
        val step4 = DemoStep(
            name = "九宫",
            title = "洛书九宫成盘",
            lines = step4Lines,
            tip = "九爻自下而上正对洛书九数，按「利4 权9 运2 / 势3 主5 时7 / 威8 产1 功6」入九宫：中宫为主、外环八位对宫相望，一盘定局。"
        )

        return PaipanDemo(
            system = SYSTEM_JIU,
            x = listOf(x1, x2, x3),
            steps = listOf(step0, step1, step2, step3, step4),
            jiu = chart
        )
    }

    /** 九爻某一行的位名，如「9 · 上中」 */
    fun ninePositionName(number: Int): String = "$number · ${YAO_POS[number - 1]}"

    /** 九爻某一行的象，如「天权」 */
    fun nineImageName(number: Int): String = "${NINE_IMAGE[number - 1]}${imageMeaning(number)}"

    private fun imageMeaning(number: Int): String =
        listOf("产", "运", "势", "利", "主", "功", "时", "威", "权")[number - 1]

    // endregion

    // region 小成图

    private fun buildXiao(x1: Int, x2: Int, x3: Int): PaipanDemo {
        val benUpper = HexagramCatalog.trigrams[x1 - 1].let { GuaInfo(it.name, it.bits, x1) }
        val benLower = HexagramCatalog.trigrams[x2 - 1].let { GuaInfo(it.name, it.bits, x2) }
        val benLines = benLower.lines + benUpper.lines
        val moving6 = (x3 - 1) % 6 + 1
        val zhiLines = benLines.toMutableList().also { it[moving6 - 1] = 1 - it[moving6 - 1] }
        val zhiLower = guaOfLines(zhiLines.subList(0, 3))
        val zhiUpper = guaOfLines(zhiLines.subList(3, 6))

        val numbers = listOf(
            XIAN_TIAN_TO_TIAN_DI[benUpper.index - 1],
            XIAN_TIAN_TO_TIAN_DI[benLower.index - 1],
            XIAN_TIAN_TO_TIAN_DI[zhiUpper.index - 1],
            XIAN_TIAN_TO_TIAN_DI[zhiLower.index - 1]
        )
        val chart = XiaoChengTuCalculator.chart(numbers)
            ?: XiaoChengTuCalculator.chart(listOf(1, 1, 1, 1))!!

        val items = listOf(
            Triple("本上", benUpper, numbers[0]),
            Triple("本下", benLower, numbers[1]),
            Triple("之上", zhiUpper, numbers[2]),
            Triple("之下", zhiLower, numbers[3])
        )

        val step0Lines = items.map { (label, gua, num) ->
            DemoLine("$label ← 天地数 $num → ${guaText(gua)}")
        } + listOf(
            DemoLine("四数合起来　${numbers.joinToString("·")}", Tone.STRONG),
            DemoLine("天地数序：1 乾　2 坤　3 艮　4 兑　5 坎　6 离　7 震　8 巽；9 归乾、10 归坤", Tone.FAINT),
            DemoLine("天地数与先天序不同：乾1 坤2 艮3 兑4 坎5 离6 震7 巽8", Tone.FAINT)
        )
        val step0 = DemoStep(
            name = "取数",
            title = "八卦取天地数",
            lines = step0Lines,
            tip = "小成图用天地数起卦：前三数本来是天、人、地三卦，第三数另定动爻得之卦，再把四个卦折回天地数，本上、本下、之上、之下各取一个天地数。"
        )

        val step1 = DemoStep(
            name = "地盘",
            title = "地盘后天八卦",
            lines = listOf(
                DemoLine("地盘固定：戴九履一、左三右七、二四为肩、六八为足"),
                DemoLine("9 离（上中）　1 坎（下中）　3 震（中左）　7 兑（中右）"),
                DemoLine("4 巽（上左）　2 坤（上右）　8 艮（下左）　6 乾（下右）"),
                DemoLine("中宫 5 无地盘卦，留待归藏", Tone.FAINT),
                DemoLine("地盘是不动的坐标，天盘是依次装进去的卦", Tone.FAINT)
            ),
            tip = "地盘是固定的后天八卦：戴九履一、左三右七、二四为肩、六八为足。天盘卦按位装进去，地盘永远不动。"
        )

        val step2 = DemoStep(
            name = "四正",
            title = "四正装卦",
            lines = listOf(
                DemoLine("本卦下 ← 本卦二三四爻 ${chart.benLines.subList(1, 4).joinToString("")} → ${itemName(items, "本下")}"),
                DemoLine("本卦上 ← 本卦三四五爻 ${chart.benLines.subList(2, 5).joinToString("")} → ${itemName(items, "本上")}"),
                DemoLine("之卦下 ← 之卦二三四爻 ${chart.zhiLines.subList(1, 4).joinToString("")} → ${itemName(items, "之下")}"),
                DemoLine("之卦上 ← 之卦三四五爻 ${chart.zhiLines.subList(2, 5).joinToString("")} → ${itemName(items, "之上")}"),
                DemoLine("四正：9 ← 本上、1 ← 本下、3 ← 之上、7 ← 之下", Tone.STRONG),
                DemoLine("互卦取法：去掉初爻与上爻，中间四爻重新成两卦", Tone.FAINT)
            ),
            tip = "四正宫装本卦与互卦：9 宫本上、1 宫本下、3 宫之上、7 宫之下；互卦由六爻中间四爻重新成两卦得到。"
        )

        val step3 = DemoStep(
            name = "四隅",
            title = "四隅装卦",
            lines = listOf(
                DemoLine("本互下 ← 本卦二三四爻 ${chart.benLines.subList(1, 4).joinToString("")} → ${itemName(items, "本下")}"),
                DemoLine("本互上 ← 本卦三四五爻 ${chart.benLines.subList(2, 5).joinToString("")} → ${itemName(items, "本上")}"),
                DemoLine("之互下 ← 之卦二三四爻 ${chart.zhiLines.subList(1, 4).joinToString("")} → ${itemName(items, "之下")}"),
                DemoLine("之互上 ← 之卦三四五爻 ${chart.zhiLines.subList(2, 5).joinToString("")} → ${itemName(items, "之上")}"),
                DemoLine("4 宫 ← 本互上　2 宫 ← 本互下　8 宫 ← 之互上　6 宫 ← 之互下", Tone.STRONG),
                DemoLine("四隅装的是互卦，所以 4/2/8/6 与 9/1/3/7 不同源", Tone.FAINT)
            ),
            tip = "四隅宫装互卦：4 巽 ← 本互上、2 坤 ← 本互下、8 艮 ← 之互上、6 乾 ← 之互下。"
        )

        val g1 = XiaoChengTuCalculator.guiCang(chart.palaces.first { it.number == 9 }.tianPan, chart.palaces.first { it.number == 1 }.tianPan)
        val g2 = XiaoChengTuCalculator.guiCang(chart.palaces.first { it.number == 3 }.tianPan, chart.palaces.first { it.number == 7 }.tianPan)
        val g3 = chart.centerUpper
        val h1 = XiaoChengTuCalculator.guiCang(chart.palaces.first { it.number == 4 }.tianPan, chart.palaces.first { it.number == 2 }.tianPan)
        val h2 = XiaoChengTuCalculator.guiCang(chart.palaces.first { it.number == 8 }.tianPan, chart.palaces.first { it.number == 6 }.tianPan)
        val h3 = chart.centerLower
        val step4 = DemoStep(
            name = "归藏",
            title = "中宫归藏",
            lines = listOf(
                DemoLine("归藏口诀：同阴异阳——两卦三爻两两相对，相异得阳、相同得阴"),
                DemoLine("本卦　${lines(g1)} 与 ${lines(g2)} 归藏 → ${chart.centerUpper.name}", Tone.STRONG),
                DemoLine("四正　${chart.palaces.first { it.number == 9 }.tianPan.name}·${chart.palaces.first { it.number == 1 }.tianPan.name} 与 ${chart.palaces.first { it.number == 3 }.tianPan.name}·${chart.palaces.first { it.number == 7 }.tianPan.name} → 中宫上 ${g3.name}"),
                DemoLine("四隅　${chart.palaces.first { it.number == 4 }.tianPan.name}·${chart.palaces.first { it.number == 2 }.tianPan.name} 与 ${chart.palaces.first { it.number == 8 }.tianPan.name}·${chart.palaces.first { it.number == 6 }.tianPan.name} → 中宫下 ${h3.name}"),
                DemoLine("中宫重卦　下 ${h3.name}、上 ${g3.name} → ${chart.centerHexName}", Tone.STRONG),
                DemoLine("四正归藏得上卦、四隅归藏得下卦，上下相重即中宫重卦", Tone.FAINT)
            ),
            tip = "归藏口诀同阴异阳：两卦三爻两两相对，相异得阳、相同得阴，即逐爻异或。四正归藏出中宫上卦，四隅归藏出中宫下卦。"
        )

        val step5Lines = ArrayList<DemoLine>()
        listOf(9, 1, 3, 7).forEach { num ->
            val p = chart.palaces.first { it.number == num }
            val r = p.relation
            if (r != null) {
                step5Lines += DemoLine(
                    "$num 宫 ${p.tianPan.name}上 ${p.diPan}下 → ${r.xiang}·${r.pattern}　${r.match} → ${r.result}"
                )
            }
        }
        step5Lines += DemoLine("四隅同理：4 巽、2 坤、8 艮、6 乾各与上卦相配", Tone.FAINT)
        step5Lines += DemoLine("阖得配吉、辟得配害、往得配亨、来得配贞；失配则凶、利、悔、吝", Tone.FAINT)
        val step5 = DemoStep(
            name = "阖辟",
            title = "阖辟往来",
            lines = step5Lines,
            tip = "天盘在上、地盘居下，两两相重。乾震艮离为升，坎坤巽兑为降：上降下升为阖、上升下降为辟、双升为往、双降为来；一阴一阳为得配。"
        )

        val xiao = XiaoData(
            numbers = numbers,
            benUpper = benUpper,
            benLower = benLower,
            zhiUpper = zhiUpper,
            zhiLower = zhiLower,
            benLines = benLines,
            zhiLines = zhiLines,
            moving6 = moving6,
            chart = chart
        )

        return PaipanDemo(
            system = SYSTEM_XIAO,
            x = listOf(x1, x2, x3),
            steps = listOf(step0, step1, step2, step3, step4, step5),
            xiao = xiao
        )
    }

    private fun itemName(items: List<Triple<String, GuaInfo, Int>>, label: String): String =
        items.first { it.first == label }.second.name

    private fun lines(gua: GuaInfo): String = gua.lines.joinToString("")

    // endregion
}
