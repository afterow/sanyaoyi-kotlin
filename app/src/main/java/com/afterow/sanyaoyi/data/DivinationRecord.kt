package com.afterow.sanyaoyi.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 一条保存下来的卦例。
 * @param dateTime 起卦所用时间（ISO-8601）
 * @param lines 三爻阴阳，逗号分隔，从下往上
 * @param changingLines 动爻位置，逗号分隔，0 为最下爻
 * @param chart 排盘结果，十二宫与四卦用 | 分隔
 * @param question 占问之事
 * @param judgment 断语
 * @param feedback 事后反馈
 */
@Entity(tableName = "divination_record")
data class DivinationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val source: String,
    val dateTime: String,
    val lines: String,
    val changingLines: String,
    val chart: String,
    val manGua: String,
    val bianGua: String,
    val question: String = "",
    val judgment: String = "",
    val feedback: String = ""
)

/** 起卦方式 */
object RecordSource {
    const val TIME = "time"
    const val RANDOM = "random"
    const val COUNTING = "counting"
    const val MANUAL = "manual"
    const val RECORD = "record"

    fun label(source: String): String = when (source) {
        TIME -> "时间排盘"
        RANDOM -> "随机排盘"
        COUNTING -> "报数排盘"
        MANUAL -> "指定排盘"
        else -> "卦例"
    }
}