package com.afterow.sanyaoyi.tabs

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.databinding.ItemHexagramBinding
import com.afterow.sanyaoyi.utils.HexagramCatalog.Hexagram

class HexagramAdapter(
    private val items: List<Hexagram>,
    private val onClick: (Hexagram) -> Unit
) : RecyclerView.Adapter<HexagramAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemHexagramBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemHexagramBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val hexagram = items[position]
        holder.binding.hexagramName.text = hexagram.name
        holder.binding.hexagramTrigram.text =
            "${hexagram.upper.nature}${hexagram.lower.nature}"
        holder.binding.root.setOnClickListener { onClick(hexagram) }
    }

    override fun getItemCount(): Int = items.size
}