package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.databinding.ActivityGlossaryBinding
import com.afterow.sanyaoyi.databinding.ItemGlossaryTermBinding
import com.afterow.sanyaoyi.glossary.Glossary
import com.afterow.sanyaoyi.utils.ShenSha

/**
 * 术语索引：把本机古籍库能查到原文的术语集中列出来。
 *
 * 八字页的神煞、十神点开就有释义与原文，但命理结构词（用神、日主、三合……）
 * 盘面上没有可点的地方，于是在学堂里开一个索引页，按「神煞 / 十神 / 命理」分类、
 * 可搜索，点词走同一个释义弹窗，底部仍是可直接跳读的古籍原文。
 *
 * 数据全部来自 assets/glossary.json（由 tools/build_glossary.py 从 217 册正文检索生成）。
 */
class GlossaryActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent = Intent(context, GlossaryActivity::class.java)

        private const val TAB_ALL = "全部"
        private const val TAB_SHENSHA = "神煞"
        private const val TAB_SHISHEN = "十神"
        private const val TAB_STRUCT = "命理"
    }

    private lateinit var binding: ActivityGlossaryBinding
    private lateinit var ui: BaziUiRenderer
    private lateinit var tabRow: LinearLayout
    private lateinit var adapter: TermAdapter

    private var category = TAB_ALL
    private var keyword = ""

    /** 索引里全部收录词（顺序即展示顺序） */
    private val allTerms: List<String> by lazy { Glossary.terms() }

    private val shishenGroup = Glossary.SHISHEN_ALL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGlossaryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ui = BaziUiRenderer(this)

        ViewCompat.setOnApplyWindowInsetsListener(binding.glossaryRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.glossaryBack.setOnClickListener { finish() }
        binding.glossaryCount.text = "${allTerms.size} 词"
        binding.glossarySubtitle.text =
            "点一个词，看它在古籍里怎么说 · 全部出自本机 217 册正文"

        tabRow = binding.glossaryTabs
        buildTabs()

        adapter = TermAdapter(emptyList()) { term ->
            ui.showTermDialog(term)
        }
        binding.glossaryList.layoutManager = LinearLayoutManager(this)
        binding.glossaryList.adapter = adapter

        binding.glossarySearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                keyword = s?.toString()?.trim().orEmpty()
                refresh()
            }
        })

        refresh()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** 分类页签：与学堂的文字页签同一套样式（选中加粗 + 朱砂下划线） */
    private fun buildTabs() {
        tabRow.removeAllViews()
        listOf(TAB_ALL, TAB_SHENSHA, TAB_SHISHEN, TAB_STRUCT).forEach { tab ->
            val on = tab == category
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(2), dp(4), 0)
                setOnClickListener {
                    if (category != tab) {
                        category = tab
                        buildTabs()
                        refresh()
                    }
                }
            }
            cell.addView(TextView(this).apply {
                text = tab
                textSize = 14f
                gravity = Gravity.CENTER
                isSingleLine = true
                typeface = runCatching {
                    androidx.core.content.res.ResourcesCompat.getFont(this@GlossaryActivity, R.font.noto_serif_sc_subset)
                }.getOrNull()
                setTypeface(typeface, if (on) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                setTextColor(AppColors.c(if (on) R.color.school_accent else R.color.school_ink_3))
            })
            cell.addView(View(this).apply {
                setBackgroundColor(AppColors.c(R.color.school_accent))
                visibility = if (on) View.VISIBLE else View.INVISIBLE
            }, LinearLayout.LayoutParams(dp(16), dp(2)).apply { topMargin = dp(2) })
            tabRow.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun kindOf(term: String): String = when {
        term in shishenGroup -> TAB_SHISHEN
        ShenSha.ALL_NAMES.contains(term) -> TAB_SHENSHA
        else -> TAB_STRUCT
    }

    private fun refresh() {
        val list = allTerms.filter { term ->
            val okCategory = when (category) {
                TAB_SHENSHA -> kindOf(term) == TAB_SHENSHA
                TAB_SHISHEN -> kindOf(term) == TAB_SHISHEN
                TAB_STRUCT -> kindOf(term) == TAB_STRUCT
                else -> true
            }
            okCategory && (keyword.isBlank() || term.contains(keyword, ignoreCase = true))
        }
        adapter = TermAdapter(list) { ui.showTermDialog(it) }
        binding.glossaryList.adapter = adapter
        val empty = list.isEmpty()
        binding.glossaryEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        binding.glossaryList.visibility = if (empty) View.GONE else View.VISIBLE
    }

    /** 术语列表：术语 + 分类 + 出处数 + 首条出处与引文 */
    private class TermAdapter(
        private val items: List<String>,
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<TermAdapter.Holder>() {

        class Holder(val binding: ItemGlossaryTermBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemGlossaryTermBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val term = items[position]
            val sources = Glossary.sources(term)
            val first = sources.firstOrNull()
            holder.binding.termName.text = term
            holder.binding.termKind.text = when {
                term in Glossary.SHISHEN_ALL -> "十神"
                ShenSha.ALL_NAMES.contains(term) -> "神煞"
                else -> "命理"
            }
            holder.binding.termCount.text = "${sources.size} 处"
            holder.binding.termSource.text = first?.label.orEmpty()
            holder.binding.termSnippet.text = first?.let { "「${it.snippet}」" }.orEmpty()
            holder.binding.root.setOnClickListener { onClick(term) }
        }
    }
}
