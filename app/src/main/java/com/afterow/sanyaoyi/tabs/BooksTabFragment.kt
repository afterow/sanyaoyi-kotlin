package com.afterow.sanyaoyi.tabs

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.BookDetailActivity
import com.afterow.sanyaoyi.GlossaryActivity
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.VerifyCalendarActivity
import com.afterow.sanyaoyi.data.BookCatalog
import com.afterow.sanyaoyi.data.BookInfo
import com.tyme.solar.SolarTime
import java.time.LocalDateTime

/**
 * 学堂：山医命相卜分类 + 卷目 + 五术古籍 225 册。
 * 简洁风格，与 App 苹果式中性灰白设计语言统一。
 */
class BooksTabFragment : Fragment(R.layout.fragment_books_tab) {

    private val categories = BookCatalog.categories
    private var currentCategory = "命"
    /** 每个分类一个卷目名（名实相符），切换分类时卷目随之切换 */
    private val volumeMap = mapOf(
        "山" to "丹道养生",
        "医" to "医家经典",
        "命" to "命理星占",
        "相" to "相术风水",
        "卜" to "易占壬遁"
    )
    private val currentVolume: String get() = volumeMap[currentCategory].orEmpty()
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
        recyclerView.layoutManager = GridLayoutManager(requireContext(), 4)
        recyclerView.adapter = adapter

        buildCategoryRow()
        buildVolumeRow()
        refreshTermCard(view)

        // 页眉「术语索引」：神煞、十神、命理结构词的原文出处集中查
        view.findViewById<View>(R.id.termIndexEntry).setOnClickListener {
            startActivity(GlossaryActivity.createIntent(requireContext()))
        }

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
                        keyword = ""
                        searchEdit.setText("")
                        buildCategoryRow()
                        buildVolumeRow()
                        refreshList()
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
                setTextColor(AppColors.c(
                    if (on) R.color.school_accent else R.color.school_ink_3))
            })
            cell.addView(android.view.View(requireContext()).apply {
                setBackgroundColor(AppColors.c(R.color.school_accent))
                visibility = if (on) android.view.View.VISIBLE else android.view.View.INVISIBLE
            }, LinearLayout.LayoutParams(dp(16), dp(2)).apply { topMargin = dp(2) })
            categoryRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildVolumeRow() {
        volumeRow.removeAllViews()
        // 每个分类一个卷目名，仅作当前分类的说明，不再显示其它分类的卷目
        val vol = currentVolume
        volumeRow.visibility = if (vol.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        if (vol.isEmpty()) return
        volumeRow.addView(TextView(requireContext()).apply {
            text = vol
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            isSingleLine = true
            typeface = try {
                androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.noto_serif_sc_subset)
            } catch (e: Exception) { typeface }
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(AppColors.c(R.color.school_accent))
            setPadding(16, 5, 16, 7)
        })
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
        val base = BookCatalog.forCategory(currentCategory)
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
