package com.afterow.sanyaoyi.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 应验率统计口径回归：PENDING 不入分母、PART 不折半、无结论返回 0 */
class VerificationStatsTest {

    @Test
    fun `待验证卦例不计入分母`() {
        val s = Verification.stats(listOf(Verification.YES, Verification.PENDING, Verification.PENDING))
        assertEquals(1, s.yes)
        assertEquals(1, s.concluded)
        assertEquals(1f, s.rate, 0.0001f)
    }

    @Test
    fun `部分应验单独计数不折半`() {
        val s = Verification.stats(listOf(Verification.YES, Verification.PART, Verification.NO))
        assertEquals(1, s.yes)
        assertEquals(1, s.part)
        assertEquals(1, s.no)
        assertEquals(3, s.concluded)
        // 只有 YES 计入分子：1/3，PART 不折半抬高
        assertEquals(1f / 3f, s.rate, 0.0001f)
    }

    @Test
    fun `无已结论卦例时应验率为零不失真`() {
        val s = Verification.stats(listOf(Verification.PENDING, Verification.PENDING))
        assertEquals(0, s.concluded)
        assertEquals(0f, s.rate, 0.0001f)
    }

    @Test
    fun `全部应验时比率为一`() {
        val s = Verification.stats(listOf(Verification.YES, Verification.YES))
        assertEquals(2, s.concluded)
        assertEquals(1f, s.rate, 0.0001f)
    }
}
