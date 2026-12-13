package com.afterow.sanyaoyi.bazi
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R

import android.view.LayoutInflater
import android.view.ViewGroup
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

private const val VISIBLE_COUNT = 10

class FortuneAdapter(
    private val onClick: (Int) -> Unit = {}
) : RecyclerView.Adapter<FortuneAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemFortuneCardBinding) :
        RecyclerView.ViewHolder(binding.root)

    private val items = mutableListOf<FortuneCard>()
    private var selectedIndex = -1

    fun submit(data: List<FortuneCard>, selected: Int) {
        items.clear()
        items.addAll(data)
        selectedIndex = selected
        notifyDataSetChanged()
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
                lp.width = list.width / VISIBLE_COUNT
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
