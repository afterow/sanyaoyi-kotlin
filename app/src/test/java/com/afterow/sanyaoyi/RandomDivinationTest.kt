package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.RandomDivination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 随机排盘（随机起卦）的单元测试。
 */
class RandomDivinationTest {

    @Test
    fun `每次起卦都是三爻加一个合法动爻`() {
        repeat(1_000) {
            val draw = RandomDivination.draw()
            assertEquals(RandomDivination.LINE_COUNT, draw.lines.size)
            assertTrue(draw.lines.all { line -> line == 0 || line == 1 })
            assertTrue(draw.changingLine in 0 until RandomDivination.LINE_COUNT)
        }
    }

    @Test
    fun `相同随机种子得到相同的卦`() {
        val first = RandomDivination.draw(Random(2026))
        val second = RandomDivination.draw(Random(2026))
        assertEquals(first, second)
    }

    @Test
    fun `随机起卦能覆盖全部八卦`() {
        val calculator = GuaCalculator()
        val trigrams = mutableSetOf<String>()
        repeat(2_000) {
            val draw = RandomDivination.draw()
            val result = calculator.toggleElement(draw.lines, listOf(draw.changingLine))
            assertEquals(GuaCalculator.RESULT_SIZE, result.size)
            trigrams.add(result[GuaCalculator.INDEX_MAN_GUA])
        }
        assertEquals(8, trigrams.size)
    }

    @Test
    fun `每个动爻位置都能被抽到`() {
        val changingLines = mutableSetOf<Int>()
        repeat(500) {
            changingLines.add(RandomDivination.draw().changingLine)
        }
        assertEquals(setOf(0, 1, 2), changingLines)
    }

    @Test
    fun `起卦结果包含完整的十二宫与四卦`() {
        val calculator = GuaCalculator()
        repeat(500) {
            val (draw, result) = RandomDivination.cast(calculator = calculator)
            assertEquals(GuaCalculator.RESULT_SIZE, result.size)
            assertTrue(result.none { value -> value.contains("未找到") })

            // 十二宫都不为空
            result.take(12).forEach { palace -> assertTrue(palace.isNotBlank()) }

            // 翻动一爻后本卦与变卦必然不同
            assertNotEquals(
                result[GuaCalculator.INDEX_MAN_GUA],
                result[GuaCalculator.INDEX_BIAN_GUA]
            )
            assertEquals(draw.lines.size, RandomDivination.LINE_COUNT)
        }
    }
}