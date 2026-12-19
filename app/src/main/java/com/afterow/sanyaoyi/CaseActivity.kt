package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.data.AppDatabase
import com.afterow.sanyaoyi.data.DivinationRecord
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.tabs.RecordAdapter
import com.afterow.sanyaoyi.utils.ElementColors
import com.tyme.solar.SolarTime
import java.time.LocalDateTime
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 我的案例：八字断事笔记与已保存的卦例放在同一处，顶部两枚分段切换。
 */
class CaseActivity : AppCompatActivity() {

    companion object {
        private const val TAB_NOTE = 0
        private const val TAB_RECORD = 1

        fun createIntent(context: Context): Intent =
            Intent(context, CaseActivity::class.java)
    }

    private var currentTab = TAB_NOTE
    private var noteCount = 0
    private var recordCount = 0

    /** 卦例分页：每页条数与当前已加载条数，滚动到底部时追加下一页 */
    private val recordPageSize = 50
    private var recordOffset = 0
    private var recordLoading = false
    private var recordHasMore = true
    private val loadedRecords = mutableListOf<DivinationRecord>()
    private lateinit var recordRecyclerView: RecyclerView

    private lateinit var noteTab: TextView
    private lateinit var recordTab: TextView
    private lateinit var noteScroll: View
    private lateinit var recordPane: View
    private lateinit var emptyView: TextView
    private lateinit var noteContainer: LinearLayout

    private val adapter = RecordAdapter(::openRecord, ::confirmDelete)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_case)

        // 顶栏避开状态栏：主题状态栏为透明，内容需下移到状态栏之下，
        // 否则「我的案例」页内容会顶到状态栏上（与首页/命盘页处理一致）
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.caseRoot)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        noteTab = findViewById(R.id.tabNote)
        recordTab = findViewById(R.id.tabRecord)
        noteScroll = findViewById(R.id.noteScroll)
        recordPane = findViewById(R.id.recordList)
        emptyView = findViewById(R.id.caseEmpty)
        noteContainer = findViewById(R.id.noteContainer)

        val list = findViewById<RecyclerView>(R.id.recordList)
        recordRecyclerView = list
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        // 滚动到底部且还有更多时，追加下一页
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0 || !recordHasMore || recordLoading) return
                val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                if (lm.findLastVisibleItemPosition() >= adapter.itemCount - 3) loadRecords(append = true)
            }
        })

        noteTab.setOnClickListener { switchTab(TAB_NOTE) }
        recordTab.setOnClickListener { switchTab(TAB_RECORD) }
        switchTab(TAB_NOTE)
    }

    override fun onResume() {
        super.onResume()
        renderNotes()
        loadRecords()
    }

    private fun switchTab(tab: Int) {
        currentTab = tab
        paintTab(noteTab, tab == TAB_NOTE)
        paintTab(recordTab, tab == TAB_RECORD)
        noteScroll.visibility = if (tab == TAB_NOTE) View.VISIBLE else View.GONE
        recordPane.visibility = if (tab == TAB_RECORD) View.VISIBLE else View.GONE
        if (tab == TAB_RECORD) loadRecords()
        updateEmpty()
    }

    private fun paintTab(view: TextView, active: Boolean) {
        view.setTextColor(if (active) getColor(R.color.bazi_ink) else getColor(R.color.bazi_ink3))
        view.setBackgroundResource(if (active) R.drawable.bg_chip_on else R.drawable.bg_book_cat_off)
        view.setTypeface(view.typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun updateEmpty() {
        val empty = when (currentTab) {
            TAB_NOTE -> noteCount == 0
            else -> recordCount == 0
        }
        emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        emptyView.text = when (currentTab) {
            TAB_NOTE -> "还没有八字笔记。\n在命盘的「断事笔记」里记下第一笔，就会出现在这里。"
            else -> "还没有保存的卦例"
        }
    }

    // ---------------------------------------------------------------- 八字笔记

    private fun renderNotes() {
        noteContainer.removeAllViews()
        val prefs = NoteStore.prefs(this)
        val charts = NoteStore.charts(prefs).filter { NoteStore.entries(prefs, it).isNotEmpty() }
        noteCount = charts.size
        noteTab.text = "八字笔记 $noteCount"
        charts.forEachIndexed { index, time ->
            noteContainer.addView(buildRow(index + 1, time, NoteStore.entries(prefs, time)))
        }
        updateEmpty()
    }

    private fun buildRow(no: Int, time: LocalDateTime, entries: List<Pair<String, String>>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16.dp(), 14.dp(), 14.dp(), 14.dp())
            setBackgroundResource(R.drawable.bg_book_item)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10.dp() }
            isClickable = true
        }

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(this).apply {
            text = "命盘$no"
            textSize = 17f
            setTextColor(getColor(R.color.bazi_ink))
            setTypeface(typeface, Typeface.BOLD)
        })
        titleRow.addView(TextView(this).apply {
            text = if (isMale()) "男" else "女"
            textSize = 12f
            setTextColor(getColor(R.color.bazi_ink3))
            setPadding(6.dp(), 0, 0, 0)
        })
        info.addView(titleRow)

        info.addView(TextView(this).apply {
            text = "阳历${time.year}年${time.monthValue}月${time.dayOfMonth}日 " +
                "%02d:%02d".format(time.hour, time.minute)
            textSize = 12.5f
            setTextColor(getColor(R.color.bazi_ink3))
            setPadding(0, 5.dp(), 0, 0)
        })

        info.addView(TextView(this).apply {
            text = "断事笔记 ${entries.size} 条"
            textSize = 11f
            setTextColor(AppColors.c(R.color.bazi_green))
            setPadding(0, 4.dp(), 0, 0)
        })
        row.addView(info)
        row.addView(buildPillars(time))
        row.addView(ImageView(this).apply {
            setBackgroundResource(R.drawable.bg_seal)
            layoutParams = LinearLayout.LayoutParams(38.dp(), 38.dp()).apply {
                marginStart = 10.dp()
            }
        })

        row.setOnClickListener { openChart(time) }
        row.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setMessage("删除这一盘的全部断事笔记？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除") { _, _ ->
                    NoteStore.write(NoteStore.prefs(this), time, emptyList())
                    renderNotes()
                }
                .show()
            true
        }
        return row
    }

    /** 右侧四柱：四列并排，天干一行、地支一行，按五行着色 */
    private fun buildPillars(time: LocalDateTime): View {
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val eight = runCatching {
            SolarTime.fromYmdHms(
                time.year, time.monthValue, time.dayOfMonth, time.hour, time.minute, 0
            ).lunarHour.eightChar
        }.getOrNull() ?: return grid

        listOf(eight.year, eight.month, eight.day, eight.hour).forEach { pillar ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = 9.dp() }
            }
            column.addView(TextView(this).apply {
                text = pillar.heavenStem.name
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.heavenStem.element.name, isDark()))
            })
            column.addView(TextView(this).apply {
                text = pillar.earthBranch.name
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ElementColors.of(pillar.earthBranch.element.name, isDark()))
                setPadding(0, 2.dp(), 0, 0)
            })
            grid.addView(column)
        }
        return grid
    }

    private fun openChart(time: LocalDateTime) {
        startActivity(BaziActivity.createIntent(this, time, if (isMale()) "男" else "女"))
    }

    private fun isMale(): Boolean =
        NoteStore.prefs(this).getString("gender", "男") != "女"

    private fun isDark(): Boolean = Appearance.isDark(this)

    // ---------------------------------------------------------------- 我的卦例

    /** 加载卦例：append=false 重置到第一页；append=true 追加下一页 */
    private fun loadRecords(append: Boolean = false) {
        if (recordLoading) return
        if (append && !recordHasMore) return
        val context = applicationContext
        recordLoading = true
        lifecycleScope.launch {
            val (page, total) = withContext(Dispatchers.IO) {
                val dao = AppDatabase.get(context).recordDao()
                val rows = dao.getPage(recordPageSize, recordOffset)
                rows to dao.count()
            }
            // lifecycleScope 随 Activity 销毁自动取消，不会回调到已销毁的界面
            if (append) loadedRecords.addAll(page) else {
                loadedRecords.clear()
                loadedRecords.addAll(page)
            }
            recordOffset = loadedRecords.size
            recordHasMore = recordOffset < total
            adapter.submit(loadedRecords)
            recordCount = total
            recordTab.text = "我的卦例 $recordCount"
            updateEmpty()
            recordLoading = false
        }
    }

    private fun openRecord(record: DivinationRecord) {
        // 编辑卦例统一走浮窗，保存/删除后刷新列表
        RecordEditorSheet.edit(this, record.id) { loadRecords() }.show()
    }

    private fun confirmDelete(record: DivinationRecord) {
        AlertDialog.Builder(this)
            .setTitle("删除卦例")
            .setMessage("确定删除「${record.manGua} 之 ${record.bianGua}」吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ -> deleteRecord(record) }
            .show()
    }

    private fun deleteRecord(record: DivinationRecord) {
        val context = applicationContext
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                AppDatabase.get(context).recordDao().deleteById(record.id)
            }
            loadRecords()
        }
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()
}