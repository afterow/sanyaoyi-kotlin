package com.afterow.sanyaoyi.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 卦例搜索与筛选的 DAO 回归测试：用内存库验证关键词模糊匹配、
 * 应验状态精确筛选、两者叠加、分页与总数口径。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordSearchTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: DivinationRecordDao

    @Before
    fun setUp() {
        db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
            "record-search-test.db"
        ).allowMainThreadQueries().build()
        dao = db.recordDao()
        dao.insertAll(SAMPLES)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `空关键词空筛选返回全部按时间倒序`() {
        val rows = dao.search("", null, 50, 0)
        assertEquals(SAMPLES.size, rows.size)
        assertEquals("泽风大过", rows.first().manGua) // createdAt 最大
    }

    @Test
    fun `关键词匹配占问之事`() {
        val rows = dao.search("感情", null, 50, 0)
        assertEquals(1, rows.size)
        assertEquals("天泽履", rows.first().manGua)
    }

    @Test
    fun `关键词匹配断语`() {
        val rows = dao.search("稳步", null, 50, 0)
        assertEquals(1, rows.size)
        assertEquals("火水未济", rows.first().manGua)
    }

    @Test
    fun `关键词匹配卦名`() {
        assertEquals(1, dao.search("山泽损", null, 50, 0).size)
        assertEquals(1, dao.search("风泽中孚", null, 50, 0).size)
    }

    @Test
    fun `关键词匹配后续反馈`() {
        val rows = dao.search("跳槽", null, 50, 0)
        assertEquals(1, rows.size)
        assertEquals("雷水解", rows.first().manGua)
    }

    @Test
    fun `关键词匹配起卦时间`() {
        val rows = dao.search("2026-12-18", null, 50, 0)
        assertEquals(1, rows.size)
        assertEquals("地雷复", rows.first().manGua)
    }

    @Test
    fun `应验状态精确筛选`() {
        assertEquals(3, dao.search("", Verification.YES, 50, 0).size)
        assertEquals(1, dao.search("", Verification.PART, 50, 0).size)
        assertEquals(1, dao.search("", Verification.NO, 50, 0).size)
        assertEquals(1, dao.search("", Verification.PENDING, 50, 0).size)
    }

    @Test
    fun `关键词与筛选叠加`() {
        // 「工作」有两条，其中一条应验、一条未应验
        assertEquals(2, dao.search("工作", null, 50, 0).size)
        assertEquals(1, dao.search("工作", Verification.YES, 50, 0).size)
        assertEquals(1, dao.search("工作", Verification.NO, 50, 0).size)
        assertTrue(dao.search("工作", Verification.PART, 50, 0).isEmpty())
    }

    @Test
    fun `分页与总数口径一致`() {
        assertEquals(SAMPLES.size, dao.searchCount("", null))
        val p1 = dao.search("", null, 3, 0)
        val p2 = dao.search("", null, 3, 3)
        assertEquals(3, p1.size)
        assertEquals(3, p2.size)
        assertTrue(p1.none { it.id in p2.map { r -> r.id } })
        assertEquals(2, dao.searchCount("工作", null))
        assertEquals(1, dao.searchCount("工作", Verification.YES))
    }

    @Test
    fun `无匹配返回空且总数为零`() {
        assertTrue(dao.search("不存在的关键词", null, 50, 0).isEmpty())
        assertEquals(0, dao.searchCount("不存在的关键词", null))
    }

    private companion object {
        private fun rec(
            id: Long, createdAt: Long, dateTime: String, manGua: String, bianGua: String,
            question: String, judgment: String, feedback: String, verification: String
        ) = DivinationRecord(
            id = id, createdAt = createdAt, source = "manual", dateTime = dateTime,
            lines = "1,1,0", changingLines = "1", chart = "", manGua = manGua, bianGua = bianGua,
            question = question, judgment = judgment, feedback = feedback, verification = verification
        )

        private val SAMPLES = listOf(
            rec(1, 100, "2026-12-18 09:00", "地雷复", "地火明夷", "今年财运", "先难后易", "", Verification.PENDING),
            rec(2, 200, "2026-12-17 10:00", "天泽履", "兑为泽", "感情走向", "有虎尾之危", "", Verification.YES),
            rec(3, 300, "2026-12-16 11:00", "火水未济", "水火既济", "工作去留", "稳步推进可成", "", Verification.YES),
            rec(4, 400, "2026-12-15 12:00", "山泽损", "风泽中孚", "合伙事宜", "损己利人需慎", "", Verification.PART),
            rec(5, 500, "2026-12-14 13:00", "雷水解", "水雷屯", "工作调动", "久旱逢甘霖", "年后跳槽成功", Verification.NO),
            rec(6, 600, "2026-12-19 14:00", "泽风大过", "泽水困", "出行平安", "栋挠之险", "", Verification.YES),
        )
    }
}
