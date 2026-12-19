package com.afterow.sanyaoyi.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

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

    @Query("SELECT * FROM divination_record WHERE id = :id")
    fun getById(id: Long): DivinationRecord?

    @Update
    fun update(record: DivinationRecord)

    @Query("DELETE FROM divination_record WHERE id = :id")
    fun deleteById(id: Long)
}