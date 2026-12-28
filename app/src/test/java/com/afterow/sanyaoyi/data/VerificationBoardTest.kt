package com.afterow.sanyaoyi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 应验看板的分组口径。
 *
 * 关键约束（与 [VerificationStats] 同源）：待验证不进分母、部分应验不折半进分子、
 * 时间解析失败时不猜时辰/月份。这三条一旦破，看板上的百分比就会与「我的」页不一致，
 * 用户会认为某一处算错——所以每条都用断言钉住。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VerificationBoardTest {

    private var nextId = 1L

    private fun record(
        source: String = RecordSource.TIME,
        dateTime: String = "2026-12-12T12:27:00",
        verification: String = Verification.PENDING,
        manGua: String = "乾为天"
    ) = DivinationRecord(
        id = nextId++,
        createdAt = 1L,
        source = source,
        dateTime = dateTime,
        lines = "[2,7,5]",
        changingLines = "[]",
        chart = "[]",
        manGua = manGua,
        bianGua = manGua,
        verification = verification
    )

    // ---------------- 时辰换算 ----------------

    @Test
    fun `子时涵盖二十三点与零点`() {
        assertEquals("23 点算子时", 0, VerificationBoard.branchIndex(23))
        assertEquals("0 点算子时", 0, VerificationBoard.branchIndex(0))
        assertEquals("1 点算丑时", 1, VerificationBoard.branchIndex(1))
        assertEquals("2 点算丑时", 1, VerificationBoard.branchIndex(2))
        assertEquals("12 点算午时", 6, VerificationBoard.branchIndex(12))
        assertEquals("22 点算亥时", 11, VerificationBoard.branchIndex(22))
    }

    @Test
    fun `时辰索引对越界小时仍落在零到十一`() {
        assertTrue(VerificationBoard.branchIndex(24) in 0..11)
        assertTrue(VerificationBoard.branchIndex(-1) in 0..11)
    }

    // ---------------- 桶的口径 ----------------

    @Test
    fun `待验证不进分母`() {
        val records = listOf(
            record(verification = Verification.YES),
            record(verification = Verification.PENDING),
            record(verification = Verification.PENDING)
        )
        val bucket = VerificationBoard.overall(records)
        assertEquals("已结论只有 1 条", 1, bucket.concluded)
        assertEquals("总数含待验证", 3, bucket.total)
        assertEquals("应验率只按已结论算", "100%", bucket.rateText)
    }

    @Test
    fun `部分应验不折半计入应验`() {
        val records = listOf(
            record(verification = Verification.YES),
            record(verification = Verification.PART)
        )
        val bucket = VerificationBoard.overall(records)
        assertEquals(1, bucket.yes)
        assertEquals(1, bucket.part)
        assertEquals("两条都进分母", 2, bucket.concluded)
        assertEquals("50% 而不是 75%", "50%", bucket.rateText)
    }

    @Test
    fun `没有结论时显示破折号而不是零百分比`() {
        val bucket = VerificationBoard.overall(listOf(record(verification = Verification.PENDING)))
        assertEquals("—", bucket.rateText)
        assertEquals(0f, bucket.rate, 0.0001f)
    }

    @Test
    fun `未知状态按待验证处理`() {
        val bucket = VerificationBoard.overall(listOf(record(verification = "unknown-state")))
        assertEquals(0, bucket.concluded)
        assertEquals(1, bucket.pending)
    }

    // ---------------- 按起卦方式 ----------------

    @Test
    fun `起卦方式按固定顺序输出且不留空桶`() {
        val records = listOf(
            record(source = RecordSource.RANDOM, verification = Verification.NO),
            record(source = RecordSource.TIME, verification = Verification.YES),
            record(source = RecordSource.TIME, verification = Verification.YES)
        )
        val buckets = VerificationBoard.bySource(records)
        assertEquals("只有两种来源有数据", 2, buckets.size)
        assertEquals("时间在前", RecordSource.TIME, buckets[0].key)
        assertEquals("随机在后", RecordSource.RANDOM, buckets[1].key)
        assertEquals(2, buckets[0].yes)
        assertEquals(1, buckets[1].no)
    }

    @Test
    fun `未知来源排在已知来源之后`() {
        val records = listOf(
            record(source = "LEGACY_NEW_ENTRY", verification = Verification.YES),
            record(source = RecordSource.MANUAL, verification = Verification.NO)
        )
        val buckets = VerificationBoard.bySource(records)
        assertEquals(2, buckets.size)
        assertEquals("已知来源先出现", RecordSource.MANUAL, buckets[0].key)
        assertEquals("未知来源原样保留在末尾", "LEGACY_NEW_ENTRY", buckets[1].key)
    }

    // ---------------- 按时辰 / 月份 ----------------

    @Test
    fun `按时辰分组从子时开始且只留有数据的时辰`() {
        val records = listOf(
            record(dateTime = "2026-12-12T00:30:00", verification = Verification.YES),
            record(dateTime = "2026-12-12T13:10:00", verification = Verification.NO)
        )
        val buckets = VerificationBoard.byHourBranch(records)
        assertEquals(2, buckets.size)
        assertEquals("子 时", buckets[0].label)
        assertEquals("未 时", buckets[1].label)
        assertEquals(1, buckets[0].yes)
        assertEquals(1, buckets[1].no)
    }

    @Test
    fun `起卦时间非法时不猜时辰`() {
        val buckets = VerificationBoard.byHourBranch(listOf(record(dateTime = "not-a-time")))
        assertTrue("脏数据不应产生任何桶", buckets.isEmpty())
    }

    @Test
    fun `按月份分组且跳过非法时间`() {
        val records = listOf(
            record(dateTime = "2026-03-01T09:00:00", verification = Verification.YES),
            record(dateTime = "2026-03-20T09:00:00", verification = Verification.PART),
            record(dateTime = "2026-11-01T09:00:00", verification = Verification.NO),
            record(dateTime = "坏数据", verification = Verification.YES)
        )
        val buckets = VerificationBoard.byMonth(records)
        assertEquals(2, buckets.size)
        assertEquals("3 月", buckets[0].label)
        assertEquals("11 月", buckets[1].label)
        assertEquals(2, buckets[0].concluded)
        assertEquals("坏数据的应验不计入任何月份", 3, buckets.sumOf { it.concluded })
    }

    // ---------------- 本卦榜 ----------------

    @Test
    fun `本卦榜只收够样本的卦并按应验率排序`() {
        val records = listOf(
            record(manGua = "乾为天", verification = Verification.YES),
            record(manGua = "乾为天", verification = Verification.YES),
            record(manGua = "乾为天", verification = Verification.YES),
            record(manGua = "坤为地", verification = Verification.YES),
            record(manGua = "坤为地", verification = Verification.YES),
            record(manGua = "坤为地", verification = Verification.NO),
            record(manGua = "水雷屯", verification = Verification.NO),
            record(manGua = "水雷屯", verification = Verification.NO)
        )
        val buckets = VerificationBoard.byHexagram(records)
        assertEquals("样本不足 3 条的卦不上榜", 2, buckets.size)
        assertEquals("乾为天 100% 居首", "乾为天", buckets[0].key)
        assertEquals("坤为地 67% 次之", "坤为地", buckets[1].key)
        assertEquals("应验 2 条", 2, buckets[1].yes)
        assertEquals("未应验 1 条", 1, buckets[1].no)
    }

    @Test
    fun `本卦榜同样同率时按已结论样本数降序`() {
        val records = listOf(
            record(manGua = "A卦", verification = Verification.YES),
            record(manGua = "A卦", verification = Verification.YES),
            record(manGua = "A卦", verification = Verification.YES),
            record(manGua = "B卦", verification = Verification.YES),
            record(manGua = "B卦", verification = Verification.YES),
            record(manGua = "B卦", verification = Verification.YES),
            record(manGua = "B卦", verification = Verification.YES)
        )
        val buckets = VerificationBoard.byHexagram(records, minConcluded = 3)
        assertEquals("同为 100%，样本多的先", "B卦", buckets[0].key)
        assertEquals("A卦", buckets[1].key)
    }

    @Test
    fun `本卦榜可按上限截断`() {
        val records = mutableListOf<DivinationRecord>()
        listOf("甲卦", "乙卦", "丙卦").forEach { name ->
            repeat(3) { records += record(manGua = name, verification = Verification.YES) }
        }
        val buckets = VerificationBoard.byHexagram(records, limit = 2)
        assertEquals(2, buckets.size)
    }

    @Test
    fun `卦名为空时归入未记卦名`() {
        val records = List(3) { record(manGua = "", verification = Verification.YES) }
        val buckets = VerificationBoard.byHexagram(records)
        assertEquals("未记卦名", buckets.single().key)
    }
}
