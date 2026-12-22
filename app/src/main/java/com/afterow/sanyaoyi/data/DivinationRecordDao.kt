package com.afterow.sanyaoyi.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

/** [DivinationRecordDao.verificationCounts] 的聚合结果行 */
data class VerificationCount(val verification: String, val count: Int)

@Dao
interface DivinationRecordDao {

    @Insert
    fun insert(record: DivinationRecord): Long

    @Insert
    fun insertAll(records: List<DivinationRecord>)

    @Query("SELECT * FROM divination_record ORDER BY createdAt DESC")
    fun getAll(): List<DivinationRecord>

    /** 分页读取：避免记录积累到数百条后一次全量加载造成卡顿 */
    @Query("SELECT * FROM divination_record ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    fun getPage(limit: Int, offset: Int): List<DivinationRecord>

    @Query("SELECT COUNT(*) FROM divination_record")
    fun count(): Int

    /**
     * 按应验状态分组计数。
     *
     * 统计页只需要「每类各多少条」，此前用 getAll() 全表取再在内存里数，
     * 记录上百条时每次都要构造上百个实体；这里让 SQLite 直接聚合。
     */
    @Query("SELECT verification, COUNT(*) AS count FROM divination_record GROUP BY verification")
    fun verificationCounts(): List<VerificationCount>

    /**
     * 搜索卦例：关键词模糊匹配占问之事、断语、后续、本卦/之卦名、起卦时间；
     * 应验状态精确筛选（null 表示不筛选——因 PENDING 本身就是空串，不能用空串当哨兵）。
     * 两者可叠加，按起卦时间倒序分页。用参数绑定而非字符串拼接，避免 SQL 注入。
     */
    @Query("""
        SELECT * FROM divination_record
        WHERE (:query = '' OR
            question LIKE '%' || :query || '%' OR
            judgment LIKE '%' || :query || '%' OR
            feedback LIKE '%' || :query || '%' OR
            manGua LIKE '%' || :query || '%' OR
            bianGua LIKE '%' || :query || '%' OR
            dateTime LIKE '%' || :query || '%')
        AND (:verification IS NULL OR verification = :verification)
        ORDER BY createdAt DESC
        LIMIT :limit OFFSET :offset
    """)
    fun search(query: String, verification: String?, limit: Int, offset: Int): List<DivinationRecord>

    /** 与 [search] 同条件的总数，用于分页与「找到 N 条」提示 */
    @Query("""
        SELECT COUNT(*) FROM divination_record
        WHERE (:query = '' OR
            question LIKE '%' || :query || '%' OR
            judgment LIKE '%' || :query || '%' OR
            feedback LIKE '%' || :query || '%' OR
            manGua LIKE '%' || :query || '%' OR
            bianGua LIKE '%' || :query || '%' OR
            dateTime LIKE '%' || :query || '%')
        AND (:verification IS NULL OR verification = :verification)
    """)
    fun searchCount(query: String, verification: String?): Int

    @Query("SELECT * FROM divination_record WHERE id = :id")
    fun getById(id: Long): DivinationRecord?

    @Update
    fun update(record: DivinationRecord)

    /**
     * 只改应验状态：列表长按面板、应验日历都走这条。
     * 不再整行读出来改一个字段再 @Update 回去，避免把并发时别处改过的内容覆盖掉。
     */
    @Query("UPDATE divination_record SET verification = :verification WHERE id = :id")
    fun updateVerification(id: Long, verification: String)

    @Query("DELETE FROM divination_record WHERE id = :id")
    fun deleteById(id: Long)
}