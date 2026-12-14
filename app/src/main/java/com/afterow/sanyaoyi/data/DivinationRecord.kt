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
 * @param feedback 后续发展（事后补记，原「反馈」字段）
 * @param verification 应验状态："" 待验证 / yes 应验 / part 部分应验 / no 未应验
 * @param verifyDate 应验时间（yyyy-MM-dd，可空）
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
    val feedback: String = "",
    val verification: String = Verification.PENDING,
    val verifyDate: String = ""
)

/** 应验状态：待验证 / 应验 / 部分应验 / 未应验 */
object Verification {
    const val PENDING = ""       // 待验证（默认值，旧数据亦为此状态）
    const val YES = "yes"        // 应验
    const val PART = "part"      // 部分应验
    const val NO = "no"          // 未应验

    fun label(value: String): String = when (value) {
        YES -> "应验"
        PART -> "部分应验"
        NO -> "未应验"
        else -> "待验证"
    }
}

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