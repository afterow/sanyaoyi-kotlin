package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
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

    internal lateinit var root: View
    internal lateinit var topBar: View
    internal lateinit var bottomBar: View
    internal lateinit var scroll: ScrollView
    internal lateinit var textLabel: TextView
    internal lateinit var titleView: TextView
    internal lateinit var progressView: TextView
    internal lateinit var seekBar: SeekBar

    internal var bookName: String = ""
    /** 章节表在后台解析完成后才可用，之前一律按「无目录」处理 */
    internal var chapters: List<BookToc.Item> = emptyList()
    internal var currentChapter = 0
    internal var restoringProgress = false
    internal var seeking = false
    /** 从盘面术语点进来时的定位锚点：字符偏移，-1 表示按上次进度续读 */
    internal var anchorOffset = -1
    /** 锚点文本（术语本身），偏移漂移时用它在附近重新定位 */
    internal var anchorText = ""

    internal val prefs by lazy { getSharedPreferences("book_reader", Context.MODE_PRIVATE) }

    // 排版状态
    internal var textSizeSp = 18f
    internal var lineSpacingDp = 8f
    internal var themeIndex = 0 // 0 纸白 1 护眼 2 夜读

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
        anchorOffset = intent.getIntExtra(EXTRA_OFFSET, -1)
        anchorText = intent.getStringExtra(EXTRA_ANCHOR).orEmpty()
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
                    resumePosition()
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
            resumePosition()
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
    internal fun stepPage(delta: Int) {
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

    internal fun applyTypeface() {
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

    internal fun applyTheme() {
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

    internal fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    // ---------- 目录 ----------

    internal fun scrollToOffset(offset: Int) {
        textLabel.post {
            val layout = textLabel.layout ?: return@post
            val off = offset.coerceIn(0, textLabel.text.length)
            val line = layout.getLineForOffset(off)
            scroll.smoothScrollTo(0, layout.getLineTop(line))
        }
        updateProgressAfterLayout()
    }

    // ---------- 进度 ----------

    internal fun updateProgress() {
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

    /**
     * 打开时定位：带锚点（从盘面术语点进来）就跳到那一段原文，否则恢复上次阅读位置。
     */
    private fun resumePosition() {
        if (jumpToAnchor()) return
        restoreProgress()
    }

    /**
     * 跳到锚点段落并高亮该术语。
     *
     * 索引里的偏移是按同一套正文规整规则算出来的，通常能直接命中；
     * 若古籍文件更新导致偏移漂移，则在 ±2000 字内就近找锚点文本，再退化到全文查找。
     */
    private fun jumpToAnchor(): Boolean {
        if (anchorOffset < 0) return false
        val full = textLabel.text?.toString().orEmpty()
        if (full.isEmpty()) return false
        val pos = locateAnchor(full)
        if (pos < 0) return false

        // 高亮命中的那一小段，翻到这一页第一眼就能看到
        val highlighted = SpannableString(full)
        val end = (pos + anchorText.length).coerceAtMost(full.length)
        if (end > pos) {
            highlighted.setSpan(
                BackgroundColorSpan(0x33C8A24A), pos, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        textLabel.text = highlighted

        textLabel.post {
            val layout = textLabel.layout ?: return@post
            restoringProgress = true
            val line = layout.getLineForOffset(pos.coerceIn(0, textLabel.text.length))
            scroll.scrollTo(0, (layout.getLineTop(line) - dp(28f)).coerceAtLeast(0))
            applyCurrentChapterByScroll()
            updateProgress()
            scroll.post { restoringProgress = false }
        }
        return true
    }

    /** 定位锚点：先试原偏移，再在附近找，最后全文查找 */
    private fun locateAnchor(full: String): Int {
        val want = anchorText
        if (want.isEmpty()) return anchorOffset.coerceIn(0, (full.length - 1).coerceAtLeast(0))
        val at = anchorOffset
        if (at >= 0 && at + want.length <= full.length && full.startsWith(want, at)) return at
        val from = (at - 2000).coerceAtLeast(0)
        val near = full.indexOf(want, from)
        if (near >= 0 && near <= at + 2000) return near
        return full.indexOf(want)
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

    companion object {
        private const val EXTRA_BOOK = "bookName"
        /** extra：打开后直接展示目录 */
        private const val EXTRA_OPEN_TOC = "openToc"
        /** extra：正文定位偏移（从盘面术语的古籍原文点进来） */
        private const val EXTRA_OFFSET = "anchorOffset"
        /** extra：锚点文本，偏移漂移时用于就近定位 */
        private const val EXTRA_ANCHOR = "anchorText"

        fun createIntent(context: Context, bookName: String): Intent =
            Intent(context, BookReaderActivity::class.java).putExtra(EXTRA_BOOK, bookName)
        fun createIntent(context: Context, bookName: String, openToc: Boolean): Intent =
            createIntent(context, bookName).putExtra(EXTRA_OPEN_TOC, openToc)

        /** 打开并精确跳到某段原文：offset 为字符偏移，anchor 为要定位、高亮的词 */
        fun createIntent(context: Context, bookName: String, offset: Int, anchor: String): Intent =
            createIntent(context, bookName)
                .putExtra(EXTRA_OFFSET, offset)
                .putExtra(EXTRA_ANCHOR, anchor)
    }
}
