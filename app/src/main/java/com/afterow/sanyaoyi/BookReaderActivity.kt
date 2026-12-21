package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.data.BookCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import android.annotation.SuppressLint
import androidx.core.content.edit

/**
 * 学堂 · 典籍阅读器。阅读手感参考 legado：
 *  - 正文铺满全屏、沉浸阅读；菜单默认隐藏
 *  - 点击屏幕「上 1/3 → 上一页、中 1/3 → 弹菜单、下 1/3 → 下一页」，滑动翻页不受影响
 *  - 菜单：顶栏(返回/书名/目录/设置) + 底栏(上一节/进度条/下一节 + 字号/主题)
 *  - 目录：智能解析古籍标题，点击精确跳转，当前章节高亮
 *  - 进度：按书名记忆滚动位置，进度条可拖动，下次打开续读
 *  - 排版：字号 A-/A+、行距、宋体；主题 纸白/护眼/夜读
 * 正文全部来自 assets/books 本地内置，离线可读。
 */
private const val NOT_COLLECTED_TEXT =
    "该书正文暂未收录。\n\n本书为现代整理类内容，开源古籍库暂无对应原文。"

class BookReaderActivity : AppCompatActivity() {

    private lateinit var root: View
    private lateinit var topBar: View
    private lateinit var bottomBar: View
    private lateinit var scroll: ScrollView
    private lateinit var textLabel: TextView
    private lateinit var titleView: TextView
    private lateinit var progressView: TextView
    private lateinit var seekBar: SeekBar

    private var bookName: String = ""
    /** 章节表在后台解析完成后才可用，之前一律按「无目录」处理 */
    private var chapters: List<BookToc.Item> = emptyList()
    private var currentChapter = 0
    private var restoringProgress = false
    private var seeking = false

    private val prefs by lazy { getSharedPreferences("book_reader", Context.MODE_PRIVATE) }

    // 排版状态
    private var textSizeSp = 18f
    private var lineSpacingDp = 8f
    private var themeIndex = 0 // 0 纸白 1 护眼 2 夜读

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_book_reader)

        root = findViewById(R.id.readerRoot)
        topBar = findViewById(R.id.readerTopBar)
        bottomBar = findViewById(R.id.readerBottomBar)
        scroll = findViewById(R.id.readerScroll)
        textLabel = findViewById(R.id.readerText)
        titleView = findViewById(R.id.readerTitle)
        progressView = findViewById(R.id.readerProgress)
        seekBar = findViewById(R.id.readerSeek)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        bookName = intent.getStringExtra(EXTRA_BOOK).orEmpty()
        val book = BookCatalog.find(bookName)
        titleView.text = bookName.ifEmpty { "典籍阅读" }

        // 读取排版偏好
        textSizeSp = prefs.getFloat("size", 18f)
        lineSpacingDp = prefs.getFloat("spacing", 8f)
        themeIndex = prefs.getInt("theme", 0)

        // 正文要先 Brotli 解压、再逐行规整、再解析目录，最大单本 1.6MB。
        // 这些都在 IO 线程做完再一次性上屏，主线程只负责渲染，避免打开瞬间白屏卡顿。
        applyTypeface()
        applyTheme()
        textLabel.text = book?.localText?.let { "正在载入正文…" } ?: NOT_COLLECTED_TEXT
        if (book?.localText != null) {
            val assetPath = book.localText
            lifecycleScope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val text = loadText(assetPath)
                    if (text.isEmpty()) "" to emptyList<BookToc.Item>()
                    else text to BookToc.parse(text)
                }
                if (isFinishing || isDestroyed) return@launch
                val (text, toc) = loaded
                textLabel.text = text.ifEmpty { NOT_COLLECTED_TEXT }
                chapters = toc
                // 正文换过之后高度才成立，重新对一次章节标题与续读位置
                scroll.post {
                    applyCurrentChapterByScroll()
                    restoreProgress()
                }
            }
        }

        // 菜单按钮
        findViewById<View>(R.id.readerBack).setOnClickListener { finish() }
        findViewById<View>(R.id.readerCatalog).setOnClickListener { showCatalog() }
        findViewById<View>(R.id.readerSettings).setOnClickListener { showSettings() }
        findViewById<View>(R.id.readerPrev).setOnClickListener { stepChapter(-1) }
        findViewById<View>(R.id.readerNext).setOnClickListener { stepChapter(1) }
        findViewById<View>(R.id.readerSizeDown).setOnClickListener { adjustSize(-1f) }
        findViewById<View>(R.id.readerSizeUp).setOnClickListener { adjustSize(1f) }
        findViewById<View>(R.id.readerThemeToggle).setOnClickListener { pickTheme((themeIndex + 1) % themes.size) }

        // legado 手感：点击屏幕三分区；滑动交还 ScrollView
        installTapZones()

        // 进度条拖动
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (!fromUser) return
                seeking = true
                val range = (scroll.getChildAt(0)?.height ?: 0) - scroll.height
                if (range > 0) scroll.scrollTo(0, (range * p / seekBar.max).toInt())
            }
            override fun onStartTrackingTouch(sb: SeekBar?) { seeking = true }
            override fun onStopTrackingTouch(sb: SeekBar?) {
                updateProgress()
                seekBar.post { seeking = false }
            }
        })

        // 滚动：更新进度记忆 + 当前章节；恢复进度
        scroll.post {
            applyCurrentChapterByScroll()
            restoreProgress()
        }
        scroll.viewTreeObserver.addOnScrollChangedListener {
            if (restoringProgress || seeking) return@addOnScrollChangedListener
            updateProgress()
            applyCurrentChapterByScroll()
        }

        if (intent.getBooleanExtra(EXTRA_OPEN_TOC, false)) {
            root.post { showCatalog() }
        }
    }

    /**
     * 点击分区：记录按下坐标与位移，抬起时若近似「点击」（位移小于阈值）则按 y 落点处理：
     * 上部上一页 / 中部弹菜单 / 下部下一页。菜单可见时，点正文任意处先收起菜单。
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun installTapZones() {
        var downX = 0f
        var downY = 0f
        var downTime = 0L
        val touchSlop = dp(10f)
        val onTouch = View.OnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x; downY = event.y; downTime = System.currentTimeMillis()
                    false // 不消费，保证 ScrollView 仍可滑动
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop
                    val quick = System.currentTimeMillis() - downTime < 600
                    if (!moved && quick) {
                        // 翻页区本质是点击：先上报 performClick，无障碍服务才能识别
                        v.performClick()
                        if (menusVisible()) {
                            hideMenus()
                        } else {
                            val h = v.height.toFloat().coerceAtLeast(1f)
                            when {
                                event.y < h / 3f -> stepPage(-1)
                                event.y > h * 2f / 3f -> stepPage(1)
                                else -> showMenus()
                            }
                        }
                    }
                    false
                }
                else -> false
            }
        }
        scroll.setOnTouchListener(onTouch)
        textLabel.setOnTouchListener(onTouch)
    }

    /** 按一屏翻页（legado 上下点击区）；有目录时仍可用底栏「上一节/下一节」跳章节 */
    private fun stepPage(delta: Int) {
        val amount = (scroll.height - dp(24f)).coerceAtLeast(dp(120f))
        scroll.smoothScrollBy(0, delta * amount)
    }

    private fun menusVisible(): Boolean = topBar.visibility == View.VISIBLE

    private fun showMenus() {
        topBar.visibility = View.VISIBLE
        bottomBar.visibility = View.VISIBLE
        updateProgress()
    }

    private fun hideMenus() {
        topBar.visibility = View.GONE
        bottomBar.visibility = View.GONE
    }

    /** 从 assets 读取本地正文；压缩行首全角空格缩进，避免窄屏换行错位 */
    private fun loadText(assetPath: String?): String {
        if (assetPath == null) return ""
        return try {
            val raw = BookCatalog.readText(this, assetPath)
            raw.lines().joinToString("\n") { line ->
                val trimmed = line.trimStart('　', ' ')
                if (trimmed.isEmpty()) ""
                else {
                    val indentCount = line.takeWhile { it == '　' || it == ' ' }.length
                    val indent = if (indentCount >= 4) "　　" else if (indentCount >= 2) "　" else ""
                    indent + trimmed
                }
            }
        } catch (e: Exception) {
            ""
        }
    }

    // ---------- 排版与主题 ----------

    private fun applyTypeface() {
        textLabel.textSize = textSizeSp
        textLabel.setLineSpacing(dp(lineSpacingDp).toFloat(), 1f)
        try {
            textLabel.typeface = androidx.core.content.res.ResourcesCompat.getFont(
                this, R.font.noto_serif_sc_subset)
        } catch (e: Exception) { }
    }

    private val themes = listOf(
        Triple("#FDFBF7", "#1A1A1A", "#5A5A5A"), // 纸白
        Triple("#F1F5EC", "#22301F", "#4F6147"), // 护眼
        Triple("#1E1E1E", "#D8D8D8", "#9A9A9A")  // 夜读
    )

    private fun applyTheme() {
        val (bg, ink, ink2) = themes[themeIndex.coerceIn(0, themes.lastIndex)]
        val bgColor = Color.parseColor(bg)
        root.setBackgroundColor(bgColor)
        textLabel.setTextColor(Color.parseColor(ink))
        topBar.setBackgroundColor(bgColor)
        bottomBar.setBackgroundColor(bgColor)
        titleView.setTextColor(Color.parseColor(ink))
        for (id in listOf(R.id.readerCatalog, R.id.readerSettings, R.id.readerPrev,
            R.id.readerNext, R.id.readerSizeDown, R.id.readerSizeUp,
            R.id.readerThemeToggle, R.id.readerProgress)) {
            findViewById<TextView>(id).setTextColor(Color.parseColor(ink2))
        }
        findViewById<TextView>(R.id.readerThemeToggle).text =
            if (themeIndex == themes.lastIndex) "日间" else "夜间"
        progressView.setTextColor(Color.parseColor(ink2))
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    // ---------- 目录 ----------

    private fun showCatalog() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(28f))
        }
        val head = TextView(this).apply {
            text = "目录 · ${chapters.size} 节"
            textSize = 18f
            setTextColor(AppColors.c(R.color.bazi_ink))
            typeface = android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(12f))
        }
        wrap.addView(head)

        if (chapters.isEmpty()) {
            wrap.addView(TextView(this).apply {
                text = "本书正文无明确章节标题，可用「上一节 / 下一节」或点击屏幕上下区域按页阅读。"
                textSize = 14f
                setTextColor(AppColors.c(R.color.bazi_ink2))
                setPadding(0, dp(20f), 0, dp(20f))
            })
        }

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        chapters.forEachIndexed { idx, ch ->
            val tv = TextView(this).apply {
                text = ch.title
                textSize = 15f
                setPadding(dp(10f), dp(11f), dp(10f), dp(11f))
                if (idx == currentChapter) {
                    setTextColor(AppColors.c(R.color.school_accent))
                    typeface = android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD)
                    setBackgroundColor(AppColors.c(R.color.school_accent_soft))
                } else {
                    setTextColor(AppColors.c(R.color.bazi_ink2))
                }
                setOnClickListener {
                    currentChapter = idx
                    scrollToOffset(ch.offset)
                    sheet.dismiss()
                }
            }
            list.addView(tv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val scrollSheet = ScrollView(this).apply { addView(list) }
        wrap.addView(scrollSheet, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        sheet.setContentView(wrap)
        sheet.show()
    }

    /** 上一节 / 下一节；无目录时按一屏翻页 */
    private fun stepChapter(delta: Int) {
        if (chapters.isNotEmpty()) {
            val next = (currentChapter + delta).coerceIn(0, chapters.lastIndex)
            if (next == currentChapter) {
                Toast.makeText(this, if (delta > 0) "已是最后一节" else "已是第一节", Toast.LENGTH_SHORT).show()
                return
            }
            currentChapter = next
            scrollToOffset(chapters[next].offset)
        } else {
            stepPage(delta)
        }
    }

    private fun scrollToOffset(offset: Int) {
        textLabel.post {
            val layout = textLabel.layout ?: return@post
            val off = offset.coerceIn(0, textLabel.text.length)
            val line = layout.getLineForOffset(off)
            scroll.smoothScrollTo(0, layout.getLineTop(line))
        }
        updateProgressAfterLayout()
    }

    // ---------- 进度 ----------

    private fun updateProgress() {
        val range = (scroll.getChildAt(0)?.height ?: 0) - scroll.height
        val pct = if (range <= 0) 100 else ((scroll.scrollY.toFloat() / range) * 100).toInt().coerceIn(0, 100)
        progressView.text = "$pct%"
        if (!seeking) seekBar.progress = (pct / 100f * seekBar.max).toInt()
        prefs.edit {
            putFloat("prog_$bookName", pct / 100f)
        }
    }

    private fun updateProgressAfterLayout() {
        textLabel.post { updateProgress() }
    }

    private fun restoreProgress() {
        val ratio = prefs.getFloat("prog_$bookName", 0f)
        if (ratio <= 0f) return
        restoringProgress = true
        scroll.post {
            val range = (scroll.getChildAt(0)?.height ?: 0) - scroll.height
            if (range > 0) scroll.scrollTo(0, (range * ratio).toInt())
            applyCurrentChapterByScroll()
            progressView.text = "${(ratio * 100).toInt()}%"
            seekBar.progress = (ratio * seekBar.max).toInt()
            scroll.post { restoringProgress = false }
        }
    }

    /** 由当前滚动位置反推所在章节序号 */
    private fun applyCurrentChapterByScroll() {
        if (chapters.isEmpty()) {
            titleView.text = bookName
            return
        }
        val layout = textLabel.layout ?: return
        val y = scroll.scrollY
        var idx = 0
        for (i in chapters.indices) {
            val line = layout.getLineForOffset(chapters[i].offset.coerceIn(0, textLabel.text.length))
            if (layout.getLineTop(line) <= y + dp(24f)) idx = i else break
        }
        currentChapter = idx
        titleView.text = chapters[idx].title
    }

    // ---------- 设置 ----------

    private fun showSettings() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(28f))
        }
        wrap.addView(TextView(this).apply {
            text = "阅读设置"
            textSize = 18f
            setTextColor(AppColors.c(R.color.bazi_ink))
            typeface = android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(14f))
        })

        wrap.addView(row("字号", arrayOf("A-", "A+"), arrayOf(
            { adjustSize(-1f) }, { adjustSize(1f) }
        )))
        wrap.addView(row("行距", arrayOf("紧凑", "标准", "宽松"), arrayOf(
            { setSpacing(4f) }, { setSpacing(8f) }, { setSpacing(14f) }
        )))
        wrap.addView(row("主题", arrayOf("纸白", "护眼", "夜读"), arrayOf(
            { pickTheme(0) }, { pickTheme(1) }, { pickTheme(2) }
        )))
        sheet.setContentView(wrap)
        sheet.show()
    }

    private fun row(label: String, btnTexts: Array<String>, actions: Array<() -> Unit>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, dp(8f))
        }
        row.addView(TextView(this).apply {
            text = label
            textSize = 15f
            setTextColor(AppColors.c(R.color.bazi_ink2))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnTexts.forEachIndexed { i, t ->
            box.addView(TextView(this).apply {
                text = t
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
                setTextColor(AppColors.c(R.color.bazi_ink))
                background = resources.getDrawable(R.drawable.bg_book_btn_ghost, null)
                setOnClickListener { actions.getOrNull(i)?.invoke() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6f) })
        }
        row.addView(box, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2.2f))
        return row
    }

    private fun adjustSize(delta: Float) {
        val next = (textSizeSp + delta).coerceIn(13f, 32f)
        if (next == textSizeSp) {
            Toast.makeText(this, if (delta > 0) "已是最大字号" else "已是最小字号", Toast.LENGTH_SHORT).show()
            return
        }
        textSizeSp = next
        prefs.edit {
            putFloat("size", textSizeSp)
        }
        applyTypeface()
    }

    private fun setSpacing(v: Float) {
        lineSpacingDp = v
        prefs.edit {
            putFloat("spacing", v)
        }
        applyTypeface()
    }

    private fun pickTheme(index: Int) {
        themeIndex = index
        prefs.edit {
            putInt("theme", index)
        }
        applyTheme()
    }

    companion object {
        private const val EXTRA_BOOK = "bookName"
        /** extra：打开后直接展示目录 */
        private const val EXTRA_OPEN_TOC = "openToc"
        fun createIntent(context: Context, bookName: String): Intent =
            Intent(context, BookReaderActivity::class.java).putExtra(EXTRA_BOOK, bookName)
        fun createIntent(context: Context, bookName: String, openToc: Boolean): Intent =
            createIntent(context, bookName).putExtra(EXTRA_OPEN_TOC, openToc)
    }
}
