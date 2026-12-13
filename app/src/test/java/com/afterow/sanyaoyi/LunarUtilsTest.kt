package com.afterow.sanyaoyi

import com.afterow.sanyaoyi.utils.GuaCalculator
import com.afterow.sanyaoyi.utils.LunarUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 时间排盘的取数测试：确保排盘使用的是传入的时间，而不是当前时间。
 */
class LunarUtilsTest {

    @Test
    fun `不同时间得到不同的排盘结果`() {
        val morning = LunarUtils.getLunarData(1990, 1, 1, 0, 30, 0, "男").chart
        val evening = LunarUtils.getLunarData(2020, 6, 15, 18, 30, 0, "女").chart

        assertEquals(GuaCalculator.RESULT_SIZE, morning.size)
        assertEquals(GuaCalculator.RESULT_SIZE, evening.size)
        assertNotEquals(morning, evening)
    }

    @Test
    fun `同一时间的排盘结果稳定`() {
        val first = LunarUtils.getLunarData(2000, 10, 1, 12, 0, 0, "男").chart
        val second = LunarUtils.getLunarData(2000, 10, 1, 12, 0, 0, "男").chart

        assertEquals(first, second)
        assertEquals(GuaCalculator.RESULT_SIZE, first.size)
        assertEquals(
            first[GuaCalculator.INDEX_MAN_GUA],
            second[GuaCalculator.INDEX_MAN_GUA]
        )
    }
}