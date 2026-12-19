package com.afterow.sanyaoyi.tabs

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordCodec
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.data.Verification
import com.afterow.sanyaoyi.databinding.ItemRecordBinding
import com.afterow.sanyaoyi.databinding.ItemRecordMonthBinding
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * 「我的卦例」列表：卦记墨简风——按月成册、衬线字、无卡片细线分隔、
 * 本卦→朱砂箭头→变卦卦图、应验状态朱砂标注。
 */
class RecordAdapter(
    private val onClick: (DivinationRecord) -> Unit,
    private val onLongClick: (DivinationRecord) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_MONTH = 0
        private const val TYPE_RECORD = 1
    }

    private sealed class Item {
        data class Month(val label: String, val count: Int) : Item()
        data class Record(val record: DivinationRecord) : Item()
    }

    private val items = mutableListOf<Item>()

    class RecordVH(val binding: ItemRecordBinding) : RecyclerView.ViewHolder(binding.root)
    class MonthVH(val view: View) : RecyclerView.ViewHolder(view)

    /**
     * 增量提交：用 DiffUtil 只刷新变化的行，避免记录增多后 notifyDataSetChanged 全量重绘造成卡顿。
     * Item 是内部私有类，这里用「按月分组后的扁平列表」做整体差异比较，比较键覆盖月份标签与记录 id/内容。
     */
    fun submit(data: List<DivinationRecord>) {
        val newItems = buildItems(data)
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = items.size
            override fun getNewListSize(): Int = newItems.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
                val a = items[oldPos]; val b = newItems[newPos]
                return when (a) {
                    is Item.Month -> b is Item.Month && a.label == b.label
                    is Item.Record -> b is Item.Record && a.record.id == b.record.id
                }
            }
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                items[oldPos] == newItems[newPos]
        })
        items.clear()
        items.addAll(newItems)
        diff.dispatchUpdatesTo(this)
    }

    /** 按起卦时间倒序、按月分组构造扁平列表（提取自 submit，便于 DiffUtil 复用） */
    private fun buildItems(data: List<DivinationRecord>): List<Item> {
        val result = mutableListOf<Item>()
        val sorted = data.sortedByDescending { parseTime(it.dateTime) }
        val countsByMonth = sorted.groupingBy { monthKey(parseTime(it.dateTime)) }.eachCount()
        var lastMonth: String? = null
        sorted.forEach { rec ->
            val key = monthKey(parseTime(rec.dateTime))
            if (key != lastMonth) {
                result.add(Item.Month(displayMonthLabel(key), countsByMonth[key] ?: 0))
                lastMonth = key
            }
            result.add(Item.Record(rec))
        }
        return result
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is Item.Month -> TYPE_MONTH
        is Item.Record -> TYPE_RECORD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_MONTH) {
            MonthVH(inflater.inflate(R.layout.item_record_month, parent, false))
        } else {
            RecordVH(ItemRecordBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Month -> bindMonth(holder as MonthVH, item)
            is Item.Record -> bindRecord(holder as RecordVH, item.record)
        }
    }

    override fun getItemCount(): Int = items.size

    private fun bindMonth(holder: MonthVH, item: Item.Month) {
        holder.view.findViewById<TextView>(R.id.monthLabel).text = item.label
        holder.view.findViewById<TextView>(R.id.monthCount).text = "${toCn(item.count)}卦"
    }

    private fun bindRecord(holder: RecordVH, record: DivinationRecord) {
        val b = holder.binding
        val time = parseTime(record.dateTime)

        // 第一行：所问之事（无则回退为卦名）+ 相对时间
        b.recordQuestion.text = record.question.ifBlank { record.manGua }
        b.recordTime.text = relativeTime(time)

        // 第二行：本卦三爻图（动爻朱砂）→ 变卦三爻图 + 各自三爻卦名 + 动爻标注。
        // lines 兼容旧数据（>3 位取前三爻）；变卦由本卦翻转各动爻得到。
        val lines = RecordCodec.decodeInts(record.lines).let { if (it.size > 3) it.take(3) else it }
            .map { if (it % 2 == 0) 0 else 1 }
        val changing = RecordCodec.decodeInts(record.changingLines).filter { it in lines.indices }
        b.glyphBen.lines = lines
        b.glyphBen.changing = changing
        b.glyphBian.lines = changedLines(lines, changing)
        b.glyphBian.changing = emptyList()
        b.recordBenName.text = record.manGua.ifBlank { "本卦" }
        b.recordBianName.text = record.bianGua.ifBlank { "变卦" }
        b.recordChanging.text = if (changing.isEmpty()) "" else "动${changing.joinToString("") { yaoName(it, lines.size) }}"

        // 第三行：来源分类 + 应验状态（彩色小圆点 + 状态文字，颜色沿用应验日历四色）
        b.recordSource.text = sourceLabel(record.source)
        b.recordVerify.text = Verification.label(record.verification)
        val stateColor = stateColor(record.verification)
        b.verifyDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(stateColor)
        }
        b.recordVerify.setTextColor(stateColor)

        b.root.setOnClickListener { onClick(record) }
        b.root.setOnLongClickListener { onLongClick(record); true }
    }

    // -------------------------------------------------------------- 工具

    private fun parseTime(raw: String): LocalDateTime =
        runCatching { LocalDateTime.parse(raw) }
            .getOrDefault(LocalDateTime.of(2000, 1, 1, 0, 0))

    private fun monthKey(t: LocalDateTime): String = "${t.year}年${t.monthValue}月"

    /** 组标签：农历月令别称（正月/冬月/腊月），跨年时带年份「25年腊月」 */
    private fun displayMonthLabel(key: String): String {
        val year = key.substringBefore("年")
        val month = key.substringAfter("年").removeSuffix("月").toIntOrNull() ?: 1
        val prefix = if (year == LocalDateTime.now().year.toString()) "" else "${year.takeLast(2)}年"
        return prefix + lunarMonthName(month)
    }

    /** 月令雅称：一月正月、十一月冬月、十二月腊月，其余沿用数字月 */
    private fun lunarMonthName(m: Int): String = when (m) {
        1 -> "正月"; 2 -> "二月"; 3 -> "三月"; 4 -> "四月"; 5 -> "五月"; 6 -> "六月"
        7 -> "七月"; 8 -> "八月"; 9 -> "九月"; 10 -> "十月"; 11 -> "冬月"; else -> "腊月"
    }

    private fun relativeTime(t: LocalDateTime): String {
        val now = LocalDateTime.now()
        val minutes = ChronoUnit.MINUTES.between(t, now)
        return when {
            minutes < 1 -> "刚刚"
            minutes < 60 -> "$minutes 分钟前"
            minutes < 60 * 24 -> "${minutes / 60} 小时前"
            minutes < 60 * 24 * 30 -> "${minutes / (60 * 24)} 天前"
            else -> "${t.monthValue}月${t.dayOfMonth}日"
        }
    }

    /** 本卦翻转各动爻得到变卦 */
    private fun changedLines(lines: List<Int>, changing: List<Int>): List<Int> {
        val result = lines.toMutableList()
        changing.forEach { idx -> if (idx in result.indices) result[idx] = 1 - result[idx] }
        return result
    }

    /** 三爻爻位名：0=初、1=中、2=上；六爻用传统一二三四五上 */
    private fun yaoName(index: Int, size: Int): String = when {
        size <= 3 -> when (index) { 0 -> "初"; 1 -> "中"; 2 -> "上"; else -> "${index + 1}" }
        else -> when (index) { 0 -> "初"; 5 -> "上"; else -> listOf("", "二", "三", "四", "五").getOrElse(index) { "${index + 1}" } }
    }

    /** 应验状态色：应验绿/部分橙/未验红/待验证灰，与应验日历一致 */
    private fun stateColor(verification: String): Int = when (verification) {
        Verification.YES -> AppColors.c(R.color.c_2e7d32)
        Verification.PART -> AppColors.c(R.color.verify_orange)
        Verification.NO -> AppColors.c(R.color.bazi_red)
        else -> AppColors.c(R.color.app_text_3)
    }

    private fun sourceLabel(source: String): String = when (source) {
        RecordSource.TIME -> "时间卦"
        RecordSource.RANDOM -> "随机卦"
        RecordSource.COUNTING -> "报数卦"
        RecordSource.MANUAL -> "手选卦"
        else -> "卦例"
    }

    /** 阿拉伯数字转中文（用于「三卦」），覆盖 1-99 */
    private fun toCn(n: Int): String {
        val digits = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
        if (n < 10) return digits[n.coerceAtLeast(0)]
        if (n < 20) return "十" + (if (n % 10 == 0) "" else digits[n % 10])
        val tens = n / 10
        return digits[tens] + "十" + (if (n % 10 == 0) "" else digits[n % 10])
    }
}
