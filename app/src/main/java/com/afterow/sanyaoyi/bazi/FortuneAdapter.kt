package com.afterow.sanyaoyi.bazi
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.databinding.ItemFortuneCardBinding
import com.afterow.sanyaoyi.utils.ElementColors

/** 大运、流年、流月共用的一张卡片 */
data class FortuneCard(
    val top: String,
    val main: String,
    /** 天干十神，显示在天干右侧 */
    val bottom: String,
    val element: String,
    /** 地支十神，显示在地支右侧 */
    val branchStar: String = "",
    /** 十二长生（大运/流年底部），其余为空 */
    val stage: String = ""
)

class FortuneAdapter(
    private val onClick: (Int) -> Unit = {}
) : RecyclerView.Adapter<FortuneAdapter.ViewHolder>() {

    companion object {
        /** 一屏并排多少张卡片：卡片宽 = 列表宽 / 该值，大运时间轴的单格宽也用这个口径 */
        const val VISIBLE_CARDS = 10
    }

    class ViewHolder(val binding: ItemFortuneCardBinding) :
        RecyclerView.ViewHolder(binding.root)

    private val items = mutableListOf<FortuneCard>()
    private var selectedIndex = -1

    /**
     * 增量提交：卡片只有「运程切换」和「选中高亮」两种变化。
     * 数据本身不变时只重绘选中态的两格，不再整表重绑。
     */
    fun submit(data: List<FortuneCard>, selected: Int) {
        val sameData = items.size == data.size && items.indices.all { items[it] == data[it] }
        if (sameData) {
            val oldSelected = selectedIndex
            selectedIndex = selected
            if (oldSelected in items.indices) notifyItemChanged(oldSelected)
            if (selected in items.indices && selected != oldSelected) notifyItemChanged(selected)
            return
        }
        val old = items.toList()
        val oldSelected = selectedIndex
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = data.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int) =
                old[oldPos].main == data[newPos].main && old[oldPos].top == data[newPos].top
            // 选中态不属于卡片数据，但要参与比较，否则选中挪到内容相同的另一格时不会重绘高亮
            override fun areContentsTheSame(oldPos: Int, newPos: Int) =
                old[oldPos] == data[newPos] &&
                    (oldPos == oldSelected) == (newPos == selected)
        })
        items.clear()
        items.addAll(data)
        selectedIndex = selected
        diff.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemFortuneCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        // 每格宽度在 onBind 里按列表宽度等分，保证五排完全一致
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        (holder.itemView.parent as? RecyclerView)?.let { list ->
            if (list.width > 0) {
                val lp = holder.itemView.layoutParams
                lp.width = list.width / VISIBLE_CARDS
                holder.itemView.layoutParams = lp
            }
        }
        val card = items[position]
        val isSelected = position == selectedIndex
        holder.binding.root.isSelected = isSelected
        holder.binding.cardTop.text = card.top
        holder.binding.cardTop.setTextColor(
            if (isSelected) AppColors.c(R.color.c_c62828) else AppColors.c(R.color.c_999999)
        )
        // 干支竖排：天干在上，地支在下
        val color = if (isSelected) AppColors.c(R.color.c_c62828) else ElementColors.of(card.element)
        holder.binding.cardStem.text = inlineStar(card.main.take(1), color, card.bottom)
        holder.binding.cardBranch.text = inlineStar(card.main.drop(1), color, card.branchStar)
        if (card.stage.isEmpty()) {
            holder.binding.cardBottom.visibility = android.view.View.GONE
        } else {
            holder.binding.cardBottom.visibility = android.view.View.VISIBLE
            holder.binding.cardBottom.text = card.stage
            holder.binding.cardBottom.setTextColor(AppColors.c(R.color.c_8a8a8a))
        }
        holder.binding.root.setOnClickListener { onClick(position) }
    }

    /** 干支大字 + 右侧小号十神，与问真一致 */
    private fun inlineStar(main: String, color: Int, star: String): CharSequence {
        val builder = android.text.SpannableStringBuilder(main)
        builder.setSpan(
            android.text.style.ForegroundColorSpan(color), 0, builder.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        if (star.isNotEmpty()) {
            val start = builder.length
            builder.append(star)
            builder.setSpan(
                android.text.style.ForegroundColorSpan(AppColors.c(R.color.c_7c7c7c)), start, builder.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(
                android.text.style.RelativeSizeSpan(0.7f), start, builder.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return builder
    }

    override fun getItemCount(): Int = items.size
}
