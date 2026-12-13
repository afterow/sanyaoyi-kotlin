package com.afterow.sanyaoyi.tabs

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.RecordSource
import com.afterow.sanyaoyi.databinding.ItemRecordBinding
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class RecordAdapter(
    private val onClick: (DivinationRecord) -> Unit,
    private val onLongClick: (DivinationRecord) -> Unit
) : RecyclerView.Adapter<RecordAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemRecordBinding) : RecyclerView.ViewHolder(binding.root)

    private val items = mutableListOf<DivinationRecord>()
    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun submit(data: List<DivinationRecord>) {
        items.clear()
        items.addAll(data)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRecordBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val record = items[position]
        holder.binding.recordTitle.text = "${record.manGua} 之 ${record.bianGua}"
        val time = runCatching {
            LocalDateTime.parse(record.dateTime).format(formatter)
        }.getOrDefault(record.dateTime)
        holder.binding.recordMeta.text = "${RecordSource.label(record.source)} · $time"
        if (record.question.isBlank()) {
            holder.binding.recordQuestion.visibility = View.GONE
        } else {
            holder.binding.recordQuestion.visibility = View.VISIBLE
            holder.binding.recordQuestion.text = record.question
        }
        holder.binding.root.setOnClickListener { onClick(record) }
        holder.binding.root.setOnLongClickListener {
            onLongClick(record)
            true
        }
    }

    override fun getItemCount(): Int = items.size
}