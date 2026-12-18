package com.afterow.sanyaoyi.utils

import kotlin.random.Random

/**
 * 随机起卦。
 *
 * 三爻卦只有三爻，「随机排盘」的做法是：每一爻随机取阳（1）或阴（0），
 * 再从三爻中随机取一爻作为动爻（0 为最下爻，2 为最上爻），
 * 最后交给 [GuaCalculator] 计算十二宫与四卦。
 */
object RandomDivination {

    /** 爻的数量：初爻、中爻、上爻 */
    const val LINE_COUNT = 3

    /** 先天八卦数量，卦序 1-8 */
    const val GUA_COUNT = 8

    /** 三才卦的经卦数量：上、中、下 */
    const val TRIGRAM_COUNT = 3

    /**
     * 一次随机起卦的结果。
     * @param lines 三爻阴阳，从下往上排列，1 为阳爻、0 为阴爻
     * @param changingLine 动爻位置，0 为最下爻
     * @param jiuyaoCodes 九爻三才卦序（先天序 1-8），上/中/下三位，供页面三使用。
     *                    三爻阴阳只能定出一个经卦,无法推出九爻三卦,故独立随机生成,
     *                    使 8×8×8=512 卦均可随机出现（书本「因数求象」:随意报三个数定卦）。
     */
    data class Draw(
        val lines: List<Int>,
        val changingLine: Int,
        val jiuyaoCodes: List<Int>
    )

    /**
     * 随机起一卦。
     * @param random 随机源；测试时可传入固定种子以复现结果
     */
    fun draw(random: Random = Random.Default): Draw {
        val lines = List(LINE_COUNT) { if (random.nextBoolean()) 1 else 0 }
        val changingLine = random.nextInt(LINE_COUNT)
        // 九爻三才卦序：三个经卦各自独立随机取先天序 1-8
        val jiuyaoCodes = List(TRIGRAM_COUNT) { random.nextInt(GUA_COUNT) + 1 }
        return Draw(lines, changingLine, jiuyaoCodes)
    }

    /**
     * 随机起卦并直接算出卦象。
     * @return 起卦结果，以及 [GuaCalculator.toggleElement] 的排盘结果
     * （前 12 项为十二宫，后 4 项为本卦、变卦、互本、互变）
     */
    fun cast(
        random: Random = Random.Default,
        calculator: GuaCalculator = GuaCalculator()
    ): Pair<Draw, List<String>> {
        val draw = draw(random)
        return draw to calculator.toggleElement(draw.lines, listOf(draw.changingLine))
    }
}