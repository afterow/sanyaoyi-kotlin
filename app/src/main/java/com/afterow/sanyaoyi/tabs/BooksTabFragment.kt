package com.afterow.sanyaoyi.tabs

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.BookDetailActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.VerifyCalendarActivity
import com.afterow.sanyaoyi.data.BookCatalog
import com.afterow.sanyaoyi.data.BookInfo
import com.tyme.solar.SolarTime
import java.time.LocalDateTime

/**
 * 学堂：山医命相卜分类 + 卷目 + 命理古籍 31 册。
 * 简洁风格，与 App 苹果式中性灰白设计语言统一。
 */
class BooksTabFragment : Fragment(R.layout.fragment_books_tab) {

    private val categories = listOf("山", "医", "命", "相", "卜")
    private var currentCategory = "命"
    private val volumes = listOf("八字命理", "紫微斗数", "七政四余")
    private var currentVolume = "八字命理"
    private var keyword = ""

    private lateinit var recyclerView: RecyclerView
    private lateinit var categoryRow: LinearLayout
    private lateinit var volumeRow: LinearLayout
    private lateinit var searchEdit: EditText
    private lateinit var adapter: BookAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        recyclerView = view.findViewById(R.id.bookList)
        categoryRow = view.findViewById(R.id.categoryRow)
        volumeRow = view.findViewById(R.id.volumeRow)
        searchEdit = view.findViewById(R.id.bookSearch)

        adapter = BookAdapter(emptyList()) { openBook(it) }
        recyclerView.layoutManager = GridLayoutManager(requireContext(), 3)
        recyclerView.adapter = adapter

        buildCategoryRow()
        buildVolumeRow()
        refreshTermCard(view)

        // 右上角小篆闲章即应期日历入口
        view.findViewById<View>(R.id.pageSeal).setOnClickListener {
            startActivity(VerifyCalendarActivity.createIntent(requireContext()))
        }

        searchEdit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                keyword = s?.toString()?.trim().orEmpty()
                refreshList()
            }
        })

        refreshList()
    }

    private fun buildCategoryRow() {
        categoryRow.removeAllViews()
        categories.forEach { cat ->
            val on = cat == currentCategory
            // Editorial 文字页签：扁平化，选中朱砂加粗 + 紧贴的朱砂下划线
            val cell = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(6, 2, 6, 0)
                setOnClickListener {
                    if (currentCategory != cat) {
                        currentCategory = cat
                        buildCategoryRow()
                        refreshList()
                        if (cat != "命") {
                            Toast.makeText(requireContext(), "$cat 门典籍整理中", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            cell.addView(TextView(requireContext()).apply {
                text = cat
                textSize = 15f
                gravity = android.view.Gravity.CENTER
                isSingleLine = true
                typeface = try {
                    androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.noto_serif_sc_subset)
                } catch (e: Exception) { typeface }
                setTypeface(typeface, if (on) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                setTextColor(resources.getColor(
                    if (on) R.color.school_accent else R.color.school_ink_3, null))
            })
            cell.addView(android.view.View(requireContext()).apply {
                setBackgroundColor(resources.getColor(R.color.school_accent, null))
                visibility = if (on) android.view.View.VISIBLE else android.view.View.INVISIBLE
            }, LinearLayout.LayoutParams(dp(16), dp(2)).apply { topMargin = dp(2) })
            categoryRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildVolumeRow() {
        volumeRow.removeAllViews()
        volumes.forEach { vol ->
            val on = vol == currentVolume
            // Editorial 卷目：纯文字，选中朱砂加粗 + 下划线
            val tv = TextView(requireContext()).apply {
                text = vol
                textSize = 14f
                gravity = android.view.Gravity.CENTER
                isSingleLine = true
                typeface = try {
                    androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.noto_serif_sc_subset)
                } catch (e: Exception) { typeface }
                setTypeface(typeface, if (on) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                setTextColor(resources.getColor(
                    if (on) R.color.school_accent else R.color.school_ink_3, null))
                setPadding(16, 5, 16, 7)
                setOnClickListener {
                    if (currentVolume != vol) {
                        currentVolume = vol
                        buildVolumeRow()
                        refreshList()
                        if (vol != "八字命理") {
                            Toast.makeText(requireContext(), "$vol 卷目整理中", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            volumeRow.addView(tv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(4); rightMargin = dp(4)
            })
        }
    }

    /** 刊头引首闲章：朱砂阳文小篆，显示当前节气末字（大雪→雪、冬至→至） */
    private fun refreshTermCard(view: View) {
        val seal = view.findViewById<TextView>(R.id.pageSeal)
        val sealChar = try {
            val now = LocalDateTime.now()
            val solarTime = SolarTime.fromYmdHms(
                now.year, now.monthValue, now.dayOfMonth,
                now.hour, now.minute, now.second
            )
            val term = solarTime.term
            if (term.name.length >= 2) term.name.substring(1) else term.name
        } catch (e: Exception) {
            "历"
        }
        seal.text = sealChar
        try {
            seal.typeface = androidx.core.content.res.ResourcesCompat.getFont(
                requireContext(), R.font.lxgw_seal_subset)
        } catch (e: Exception) { }
    }

    private fun refreshList() {
        if (currentCategory != "命" || currentVolume != "八字命理") {
            adapter = BookAdapter(emptyList()) { openBook(it) }
            recyclerView.adapter = adapter
            return
        }
        val base = BookCatalog.bazi
        val filtered = if (keyword.isBlank()) base else base.filter {
            it.name.contains(keyword, ignoreCase = true) || it.author.contains(keyword, ignoreCase = true)
        }
        adapter = BookAdapter(filtered) { openBook(it) }
        recyclerView.adapter = adapter
    }

    private fun openBook(book: BookInfo) {
        startActivity(Intent(requireContext(), BookDetailActivity::class.java).apply {
            putExtra("bookName", book.name)
        })
    }
}
