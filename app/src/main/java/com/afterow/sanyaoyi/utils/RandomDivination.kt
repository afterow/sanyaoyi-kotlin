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

    /**
     * 一次随机起卦的结果。
     * @param lines 三爻阴阳，从下往上排列，1 为阳爻、0 为阴爻
     * @param changingLine 动爻位置，0 为最下爻
     */
    data class Draw(
        val lines: List<Int>,
        val changingLine: Int
    )

    /**
     * 随机起一卦。
     * @param random 随机源；测试时可传入固定种子以复现结果
     */
    fun draw(random: Random = Random.Default): Draw {
        val lines = List(LINE_COUNT) { if (random.nextBoolean()) 1 else 0 }
        val changingLine = random.nextInt(LINE_COUNT)
        return Draw(lines, changingLine)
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