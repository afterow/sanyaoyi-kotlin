package com.afterow.sanyaoyi

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.databinding.ActivityBaziBinding
import java.time.LocalDateTime

/**
 * 笔记管理控制器：负责笔记的读写、编辑态与列表渲染。
 * 只依赖 Context / Binding / 数据回调，不持有 Activity 强引用，便于独立测试与复用。
 */
class BaziNoteController(
    private val context: Context,
    private val binding: ActivityBaziBinding,
    private val birthTimeProvider: () -> LocalDateTime,
    private val labelProvider: () -> String,
    private val colors: BaziUiRenderer,
    private val leave: () -> Unit
) {
    /** 正在编辑的历史笔记下标，-1 表示新写一条 */
    private var noteEditIndex = -1

    private fun prefs() = NoteStore.prefs(context)

    private fun noteEntries(): MutableList<Pair<String, String>> =
        NoteStore.entries(prefs(), birthTimeProvider())

    private fun writeNoteEntries(entries: List<Pair<String, String>>) {
        NoteStore.write(prefs(), birthTimeProvider(), entries)
    }

    private fun Int.dp(): Int = (this * context.resources.displayMetrics.density).toInt()

    /** 切到别的页再回来，草稿和编辑态都保留 */
    fun bindNote() = renderNoteList()

    fun saveNote() {
        val content = binding.noteInput.text.toString().trim()
        if (content.isEmpty()) {
            Toast.makeText(context, "先写点内容", Toast.LENGTH_SHORT).show()
            return
        }
        val entries = noteEntries()
        if (noteEditIndex in entries.indices) {
            // 编辑态：就地覆盖那一条，时间标签沿用原来的
            val old = entries[noteEditIndex]
            entries[noteEditIndex] = old.first to content
            writeNoteEntries(entries)
            exitNoteEditing()
            Toast.makeText(context, "已更新", Toast.LENGTH_SHORT).show()
        } else {
            entries += labelProvider() to content
            writeNoteEntries(entries)
            binding.noteInput.setText("")
            Toast.makeText(context, "已记下", Toast.LENGTH_SHORT).show()
        }
        renderNoteList()
    }

    /** 以指定标签追加一条笔记（供 AI 解读存入用），不碰输入区草稿 */
    fun saveEntry(label: String, content: String) {
        if (content.isEmpty()) return
        val entries = noteEntries()
        entries += label to content
        writeNoteEntries(entries)
        renderNoteList()
    }

    /** 退出编辑态，把按钮文案复位 */
    fun exitNoteEditing() {
        noteEditIndex = -1
        binding.noteInput.setText("")
        binding.noteSaveButton.text = "保存笔记"
        binding.noteEditCancel.visibility = View.GONE
    }

    /** 有没保存的草稿就问一句，别让内容白丢 */
    fun hasNoteDraft(): Boolean =
        binding.noteInput.text.toString().trim().isNotEmpty()

    fun confirmLeaveNotes() {
        AlertDialog.Builder(context)
            .setTitle("笔记还没保存")
            .setMessage("离开前要把这段内容记下来吗？")
            .setNegativeButton("直接离开") { _, _ -> exitNoteEditing(); leave() }
            .setNeutralButton("取消", null)
            .setPositiveButton("保存") { _, _ -> saveNote(); leave() }
            .show()
    }

    fun renderNoteList() {
        val list = binding.noteList
        list.removeAllViews()
        val entries = noteEntries()
        binding.noteHistoryTitle.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
        entries.asReversed().forEachIndexed { reversedIndex, pair ->
            val label = pair.first
            val content = pair.second
            val realIndex = entries.size - 1 - reversedIndex
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 8.dp(), 0, 8.dp())
            }
            row.addView(TextView(context).apply {
                text = if (label.isEmpty()) content else "$content\n$label"
                textSize = 13f
                setTextColor(colors.baziInk())
                setLineSpacing(0f, 1.2f)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
            })
            row.addView(TextView(context).apply {
                text = "编辑"
                textSize = 12f
                setTextColor(colors.baziGreen())
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12.dp(), 0, 0, 0)
                setOnClickListener {
                    // 用列表索引定位，而非内容匹配——两条内容相同的笔记也能分别编辑
                    if (realIndex in noteEntries().indices) {
                        noteEditIndex = realIndex
                        binding.noteInput.setText(content)
                        binding.noteInput.setSelection(content.length)
                        binding.noteSaveButton.text = "保存修改"
                        binding.noteEditCancel.visibility = View.VISIBLE
                        binding.noteInput.requestFocus()
                        Toast.makeText(
                            context, "修改后点「保存修改」", Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            })
            row.addView(TextView(context).apply {
                text = "删除"
                textSize = 12f
                setTextColor(colors.baziInk3())
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12.dp(), 0, 0, 0)
                setOnClickListener {
                    // 用列表索引定位，避免内容相同的笔记被误删
                    val current = noteEntries()
                    if (realIndex in current.indices) {
                        current.removeAt(realIndex)
                        if (noteEditIndex == realIndex) exitNoteEditing()
                        else if (noteEditIndex > realIndex) noteEditIndex--
                        writeNoteEntries(current)
                        renderNoteList()
                    }
                }
            })
            list.addView(row)
            list.addView(View(context).apply {
                setBackgroundColor(colors.baziSep())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()
                )
            })
        }
    }
}
