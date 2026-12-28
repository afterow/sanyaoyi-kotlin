package com.afterow.sanyaoyi.data

import java.time.LocalDateTime

/**
 * 应验看板：把卦例按维度聚合成可比较的桶。
 *
 * 与 [VerificationStats] 的口径保持一致：**只有已给出结论的卦例进分母**
 * （应验 + 部分应验 + 未应验），待验证不参与，部分应验单独计数、不折半计入分子。
 * 这样看板上的百分比与「我的」页显示的总应验率永远同源，不会出现两个数。
 *
 * 纯函数、不碰数据库与视图，便于单测；界面只负责把桶画成条。
 */
object VerificationBoard {

    /** 十二时辰（子时跨零点，见 [branchIndex]） */
    val BRANCHES = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

    /** 一个统计桶：三个已结论状态 + 待验证 */
    data class Bucket(
        val key: String,
        val label: String,
        val yes: Int = 0,
        val part: Int = 0,
        val no: Int = 0,
        val pending: Int = 0
    ) {
        /** 已给出结论的样本数（分母） */
        val concluded: Int get() = yes + part + no

        /** 总样本数（含待验证），用于判断这个维度有没有数据 */
        val total: Int get() = concluded + pending

        /**
         * 应验率：分子只算「应验」，部分应验不折半。
         * 没有已结论样本时返回 0，调用方应显示「—」而不是 0%。
         */
        val rate: Float get() = if (concluded == 0) 0f else yes.toFloat() / concluded

        /** 看板上显示的比例文案，无结论时是破折号 */
        val rateText: String
            get() = if (concluded == 0) "—" else "${Math.round(rate * 100)}%"

        fun plus(verification: String): Bucket = when (verification) {
            Verification.YES -> copy(yes = yes + 1)
            Verification.PART -> copy(part = part + 1)
            Verification.NO -> copy(no = no + 1)
            else -> copy(pending = pending + 1)
        }
    }

    /** 12 个时辰的索引：23 点与 0 点都算子时 */
    fun branchIndex(hour: Int): Int = Math.floorMod((hour + 1) / 2, 12)

    /** 全部卦例的总览 */
    fun overall(records: List<DivinationRecord>): Bucket =
        records.fold(Bucket("all", "全部")) { acc, r -> acc.plus(r.verification) }

    /**
     * 按起卦方式分组。
     * 顺序固定为 时间 / 随机 / 报数 / 指定 / 卦例，不留空桶，只保留有数据的项。
     */
    fun bySource(records: List<DivinationRecord>): List<Bucket> {
        val order = listOf(
            RecordSource.TIME, RecordSource.RANDOM, RecordSource.COUNTING,
            RecordSource.MANUAL, RecordSource.RECORD
        )
        // 已认识的来源用固定文案，未知来源（旧数据/未来的新入口）原样保留在末尾
        val known = order.associateWith { Bucket(it, RecordSource.label(it)) }
        val map = LinkedHashMap<String, Bucket>()
        for (record in records) {
            val base = map[record.source] ?: known[record.source]
                ?: Bucket(record.source, RecordSource.label(record.source))
            map[record.source] = base.plus(record.verification)
        }
        val ordered = order.mapNotNull { map[it] }
        val extra = map.values.filter { it.key !in order }
        return (ordered + extra).filter { it.total > 0 }
    }

    /** 按时辰分组，顺序从子时起；只保留有数据的时辰 */
    fun byHourBranch(records: List<DivinationRecord>): List<Bucket> {
        val buckets = BRANCHES.mapIndexed { i, b -> Bucket("h$i", "$b 时") }.toMutableList()
        for (record in records) {
            // 起卦时间解析失败时跳过，不猜时辰（脏数据不能算进分母）
            val hour = runCatching { LocalDateTime.parse(record.dateTime).hour }.getOrNull() ?: continue
            val i = branchIndex(hour)
            buckets[i] = buckets[i].plus(record.verification)
        }
        return buckets.filter { it.total > 0 }
    }

    /** 按公历月份（1-12）分组，只保留有数据的月份 */
    fun byMonth(records: List<DivinationRecord>): List<Bucket> {
        val buckets = (1..12).map { Bucket("m$it", "$it 月") }.toMutableList()
        for (record in records) {
            val month = runCatching { LocalDateTime.parse(record.dateTime).monthValue }.getOrNull() ?: continue
            buckets[month - 1] = buckets[month - 1].plus(record.verification)
        }
        return buckets.filter { it.total > 0 }
    }

    /**
     * 本卦应验率榜：样本太少时排名没有意义，默认至少 3 条已结论才进榜。
     * 排序：应验率降序 → 已结论样本数降序 → 卦名（保证结果稳定）。
     */
    fun byHexagram(records: List<DivinationRecord>, minConcluded: Int = 3, limit: Int = 5): List<Bucket> {
        val buckets = LinkedHashMap<String, Bucket>()
        for (record in records) {
            val name = record.manGua.ifBlank { "未记卦名" }
            buckets[name] = (buckets[name] ?: Bucket(name, name)).plus(record.verification)
        }
        return buckets.values
            .filter { it.concluded >= minConcluded }
            .sortedWith(compareByDescending<Bucket> { it.rate }.thenByDescending { it.concluded }.thenBy { it.key })
            .take(limit)
    }
}
