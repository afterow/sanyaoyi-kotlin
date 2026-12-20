package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.afterow.sanyaoyi.bazi.FortuneAdapter
import com.afterow.sanyaoyi.bazi.FortuneCard
import com.afterow.sanyaoyi.databinding.ActivityBaziBinding
import com.afterow.sanyaoyi.utils.BaziTextUtils
import com.afterow.sanyaoyi.utils.ElementColors
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen
import com.afterow.sanyaoyi.utils.SolarCorrection
import com.google.android.material.tabs.TabLayout
import com.tyme.eightchar.ChildLimit
import com.tyme.eightchar.DecadeFortune
import com.tyme.eightchar.EightChar
import com.tyme.enums.Gender
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle
import com.tyme.sixtycycle.SixtyCycleDay
import com.tyme.sixtycycle.SixtyCycleYear
import com.tyme.solar.SolarTerm
import com.afterow.sanyaoyi.data.NoteStore
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.tyme.solar.SolarTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader.TileMode
import java.time.temporal.ChronoUnit
import android.text.TextUtils
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.method.LinkMovementMethod
import android.content.res.Configuration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.FileProvider
import com.afterow.sanyaoyi.bazi.FlowLayout
import com.afterow.sanyaoyi.bazi.NatalChartView
import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.view.Window
import java.io.File

/**
 * 八字排盘，版式对照「问真八字」：四柱主星、藏干副星、星运自坐、空亡纳音、神煞，
 * 下方接大运、流年、流月三排。
 */
class BaziActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_DATETIME = "baziDateTime"
        private const val EXTRA_GENDER = "baziGender"
        private const val EXTRA_INSTANT = "baziInstant"
        private const val PREF = "bazi"
        internal const val KEY_GENDER = "gender"
        private const val KEY_CITY = "city"
        private const val KEY_LONGITUDE = "longitude"

        fun createIntent(
            context: Context,
            dateTime: LocalDateTime,
            gender: String? = null,
            instant: Boolean = false
        ): Intent = Intent(context, BaziActivity::class.java).apply {
            putExtra(EXTRA_DATETIME, dateTime.toString())
            putExtra(EXTRA_INSTANT, instant)
            if (gender != null) putExtra(EXTRA_GENDER, gender)
        }

        internal val TERMS = listOf(
            "立春", "惊蛰", "清明", "立夏", "芒种", "小暑",
            "立秋", "白露", "寒露", "立冬", "大雪", "小寒"
        )
    }

    internal lateinit var vm: BaziViewModel
    internal lateinit var ui: BaziUiRenderer
    internal lateinit var noteController: BaziNoteController

    /** 是否已经完成首次渲染；用于 onResume 时判断是否需要按最新排盘配置重绘表格 */
    private var hasRendered = false

    /** 上次渲染时的排盘配置签名，与 [PaipanPrefs.signature] 比对决定要不要重绘 */
    private var prefsSignature = 0

    /** 基本信息面板是否已构建（含 330dp 天体图，重建代价最大），构建过就复用 */
    internal var infoPanelBuilt = false

    // View 引用与适配器属于 UI 层，仍由 Activity 持有
    internal var detailShenShaLabel: TextView? = null
    internal val detailShenShaCells = mutableListOf<TextView>()
    internal lateinit var binding: ActivityBaziBinding

    // 业务状态委托给 ViewModel：显式 get/set 保证在 onCreate 中 vm 初始化后才访问
    internal var detailShenShaExpanded: Boolean
        get() = vm.detailShenShaExpanded
        set(value) { vm.detailShenShaExpanded = value }
    internal var detailShenShaData: List<List<String>>
        get() = vm.detailShenShaData
        set(value) { vm.detailShenShaData = value }
    /** 细盘干支关系聚焦列（-1=默认日主） */
    internal var relationFocusCol: Int
        get() = vm.relationFocusCol
        set(value) { vm.relationFocusCol = value }
    /** 独立关系图可见类型 */
    internal var relationFilter: Set<String>
        get() = vm.relationFilter
        set(value) { vm.relationFilter = value }
    internal var solarTime: SolarTime
        get() = vm.solarTime
        set(value) { vm.solarTime = value }
    internal var birthTime: LocalDateTime
        get() = vm.birthTime
        set(value) { vm.birthTime = value }
    internal var eightChar: EightChar
        get() = vm.eightChar
        set(value) { vm.eightChar = value }
    internal var gender: Gender
        get() = vm.gender
        set(value) { vm.gender = value }
    internal var locationName: String
        get() = vm.locationName
        set(value) { vm.locationName = value }
    internal var longitude: Double?
        get() = vm.longitude
        set(value) { vm.longitude = value }
    internal var chartTime: LocalDateTime
        get() = vm.chartTime
        set(value) { vm.chartTime = value }
    internal var shenShaColumns: List<List<String>>
        get() = vm.shenShaColumns
        set(value) { vm.shenShaColumns = value }
    private var tabIndex: Int
        get() = vm.tabIndex
        set(value) { vm.tabIndex = value }
    internal var decades: List<DecadeFortune>
        get() = vm.decades
        set(value) { vm.decades = value }
    private var minors: List<SixtyCycle>
        get() = vm.minors
        set(value) { vm.minors = value }
    internal var days: List<SixtyCycleDay>
        get() = vm.days
        set(value) { vm.days = value }
    internal var years: List<SixtyCycleYear>
        get() = vm.years
        set(value) { vm.years = value }
    internal var decadeIndex: Int
        get() = vm.decadeIndex
        set(value) { vm.decadeIndex = value }
    internal var yearIndex: Int
        get() = vm.yearIndex
        set(value) { vm.yearIndex = value }
    internal var monthIndex: Int
        get() = vm.monthIndex
        set(value) { vm.monthIndex = value }
    private var minorIndex: Int
        get() = vm.minorIndex
        set(value) { vm.minorIndex = value }
    private var decadeListSelection: Int
        get() = vm.decadeListSelection
        set(value) { vm.decadeListSelection = value }
    internal var dayIndex: Int
        get() = vm.dayIndex
        set(value) { vm.dayIndex = value }
    internal var hours: List<com.tyme.sixtycycle.SixtyCycleHour>
        get() = vm.hours
        set(value) { vm.hours = value }
    internal var hourIndex: Int
        get() = vm.hourIndex
        set(value) { vm.hourIndex = value }
    private var taijiStem: HeavenStem?
        get() = vm.taijiStem
        set(value) { vm.taijiStem = value }
    internal var taijiPicking: Boolean
        get() = vm.taijiPicking
        set(value) { vm.taijiPicking = value }
    internal var fetalBodyMode: Boolean
        get() = vm.fetalBodyMode
        set(value) { vm.fetalBodyMode = value }
    private var instantMode: Boolean
        get() = vm.instantMode
        set(value) { vm.instantMode = value }

    internal val baseStem: HeavenStem get() = vm.baseStem
    internal val isDayMaster: Boolean get() = vm.isDayMaster

    /** 五排运程卡片（大运/流年/流月/流日/流时）的渲染与联动 */
    internal lateinit var rows: BaziFortuneRows

    /** 基本信息面板（天体图、对照表、五行、神煞） */
    internal lateinit var basicInfo: BaziBasicInfo

    /** 分享长图 */
    internal lateinit var shareRenderer: BaziShareRenderer

    /** 断事笔记里的 AI 解读 */
    internal lateinit var aiReading: BaziAiReading

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = androidx.lifecycle.ViewModelProvider(this)[BaziViewModel::class.java]
        ui = BaziUiRenderer(this)
        binding = ActivityBaziBinding.inflate(layoutInflater)
        setContentView(binding.root)
        noteController = BaziNoteController(
            context = this,
            binding = binding,
            birthTimeProvider = { vm.birthTime },
            labelProvider = { vm.noteLabel() },
            colors = ui,
            leave = { finish() }
        )

        rows = BaziFortuneRows(this, vm, binding).apply {
            onTablesDirty = { if (tabIndex == 2) buildDetailTable() }
            onFortuneChanged = {
                if (taijiStem != null || taijiPicking) {
                    updateTaijiBar()
                    if (tabIndex == 1) buildBasicTable()
                }
            }
        }

        basicInfo = BaziBasicInfo(this)
        shareRenderer = BaziShareRenderer(this)
        aiReading = BaziAiReading(this)

        // 顶栏避开状态栏
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        val dateTime = intent.getStringExtra(EXTRA_DATETIME)
            ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?: LocalDateTime.now()
        instantMode = intent.getBooleanExtra(EXTRA_INSTANT, false)
        birthTime = dateTime
        solarTime = SolarTime.fromYmdHms(
            dateTime.year, dateTime.monthValue, dateTime.dayOfMonth,
            dateTime.hour, dateTime.minute, dateTime.second
        )

        gender = when {
            intent.getStringExtra(EXTRA_GENDER) == "女" -> Gender.WOMAN
            getSharedPreferences(PREF, MODE_PRIVATE).getString(KEY_GENDER, "男") == "女" -> Gender.WOMAN
            else -> Gender.MAN
        }

        val prefs = getSharedPreferences(PREF, MODE_PRIVATE)
        locationName = prefs.getString(KEY_CITY, null) ?: "不校正（北京时间）"
        longitude = prefs.getString(KEY_LONGITUDE, null)?.toDoubleOrNull()

        binding.backButton.setOnClickListener { finish() }
        // 性别切换入口从顶部按钮移到信息卡片的「乾造/坤造」（nameText）
        binding.nameText.setOnClickListener {
            gender = if (gender == Gender.MAN) Gender.WOMAN else Gender.MAN
            getSharedPreferences(PREF, MODE_PRIVATE).edit()
                .putString(KEY_GENDER, if (gender == Gender.MAN) "男" else "女")
                .apply()
            render()
        }

        binding.noteSaveButton.setOnClickListener { saveNote() }
        binding.noteEditCancel.setOnClickListener { exitNoteEditing() }
        binding.noteAiButton.setOnClickListener { aiReading.open() }
        binding.noteAiSaveButton.setOnClickListener { aiReading.saveToNote() }
        binding.moreButton.setOnClickListener { showMoreMenu() }
        binding.todayButton.setOnClickListener { rows.jumpToToday() }
        binding.taijiState.setOnClickListener {
            if (!taijiPicking) {
                taijiPicking = true
                refreshTables()
            }
        }
        binding.taijiAction.setOnClickListener {
            when {
                taijiPicking -> {
                    taijiPicking = false
                    refreshTables()
                }
                taijiStem != null -> resetTaiji()
                else -> {
                    taijiPicking = true
                    refreshTables()
                }
            }
        }
        binding.fetalToggle.setOnClickListener {
            fetalBodyMode = !fetalBodyMode
            updateFetalSwitch()
            // 胎命身三列只在基本命盘展示（细盘列已满），在细盘点击时切回基本命盘
            when (tabIndex) {
                2 -> binding.tabs.getTabAt(1)?.select()
                1 -> buildBasicTable()
            }
        }
        binding.instantButton.setOnClickListener {
            startActivity(
                createIntent(
                    this,
                    LocalDateTime.now(),
                    if (gender == Gender.MAN) "男" else "女",
                    instant = true
                )
            )
        }

        setupRecycler(binding.decadeList)
        setupRecycler(binding.yearList)
        setupRecycler(binding.monthList)
        setupRecycler(binding.dayList)
        // 适配器随 Activity 只绑定一次：之后每次刷新只 submit 数据，
        // 不再重复 `list.adapter = adapter`（那会丢掉旧 adapter 上的滚动/动画状态，也白跑一次重绑）

        listOf("基本信息", "基本命盘", "专业细盘", "断事笔记").forEach {
            binding.tabs.addTab(binding.tabs.newTab().setText(it))
        }
        binding.tabs.getTabAt(1)?.select()
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                tabIndex = tab.position
                applyTab()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}

            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        render()
    }

    private fun setupRecycler(list: RecyclerView) {
        list.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        list.overScrollMode = View.OVER_SCROLL_NEVER
    }

    internal fun render() {
        // 排盘与大运生成是纯数据计算，放到后台线程；结果写回 vm 后回主线程渲染 UI
        lifecycleScope.launch {
            vm.computeAll()
            infoPanelBuilt = false
            binding.basicInfoPanel.removeAllViews()
            renderUi()
            hasRendered = true
        }
    }

    /**
     * 从「我的 → 排盘配置」返回时，字段显示开关可能已变化。
     * 用配置签名判断「到底动没动过」：签名一致直接跳过，避免每次回前台都整页重建；
     * 真变了才清掉缓存的基本信息面板并重绘当前页签。
     */
    override fun onResume() {
        super.onResume()
        if (!hasRendered) return
        if (PaipanPrefs.signature(this) == prefsSignature) return
        infoPanelBuilt = false
        binding.basicInfoPanel.removeAllViews()
        applyTab()
    }

    /** 主线程渲染：vm 数据已由 computeAll 就绪 */
    private fun renderUi() {
        val lunarHour = solarTime.lunarHour
        val isMale = gender == Gender.MAN
        val age = vm.actualAge()

        binding.titleText.text = if (instantMode) "即时局" else "八字排盘"
        // 已经是即时局时不再提供入口，避免反复点击不断叠加新页面
        binding.instantButton.visibility = if (instantMode) View.GONE else View.VISIBLE
        binding.zodiacBadge.setImageResource(zodiacRes(eightChar.year.earthBranch.name))
        binding.nameText.text = when {
            instantMode -> "即时局"
            isMale -> "乾造"
            else -> "坤造"
        }
        binding.ageText.text = if (instantMode || age <= 0) "" else "周岁 $age 岁"
        // 阴历 + 时辰（造别由右侧 nameText 显示），参考问真排在同一行
        binding.lunarText.text = "阴历：" + lunarHour.toString().removePrefix("农历").trim()
        // 阳历独占一行，日期+时刻完整显示，避免被右侧按钮区挤占而截断
        binding.solarText.text = String.format(
            "阳历：%d年%d月%d日 %02d:%02d",
            birthTime.year, birthTime.monthValue, birthTime.dayOfMonth,
            birthTime.hour, birthTime.minute
        )
        updateFetalSwitch()

        buildFortunes()
        applyTab()
    }

    private fun applyTab() {
        val isInfo = tabIndex == 0
        val isNote = tabIndex == 3
        val isTable = tabIndex == 1 || tabIndex == 2
        binding.basicInfoPanel.visibility = if (isInfo) View.VISIBLE else View.GONE
        binding.notePanel.visibility = if (isNote) View.VISIBLE else View.GONE
        binding.tableCard.visibility = if (isTable) View.VISIBLE else View.GONE
        binding.detailHintText.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        // 运程卡（大运/小运/流年/流月/流日）只在专业细盘展示；基本命盘只保留四柱命盘，
        // 与问真一致——基本盘不显示大运、流年，小运归入细盘的大运组
        binding.fortuneSection.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        // 排盘配置「细盘」里的大运/流年/流月/流日开关，真正控制专业细盘对应行显隐
        applyFortuneRowVisibility()
        // 起运/交运/司令属运程信息，问真仅在专业细盘展示，基本命盘隐藏
        binding.fortuneMetaBar.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        // 日主＋五行统计、胎元/胎息/命宫/身宫：仅专业细盘保留，基本命盘等其余页签隐藏
        binding.elementText.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        binding.extraText.visibility = if (tabIndex == 2) View.VISIBLE else View.GONE
        binding.taijiBar.visibility = if (isTable && taijiPicking) View.VISIBLE else View.GONE
        if (isTable) {
            updateTaijiBar()
        }
        when {
            // 基本信息面板内容只依赖排盘数据与配置，构建一次后复用；数据或配置变了才由外部置位重建
            isInfo -> if (!infoPanelBuilt) basicInfo.build()
            isNote -> bindNote()
            tabIndex == 2 -> buildDetailTable()
            else -> buildBasicTable()
        }
        // 记下本次渲染用的配置快照，供 onResume 比对
        prefsSignature = PaipanPrefs.signature(this)
    }

    /**
     * 排盘配置「细盘」里的大运/流年/流月/流日开关，控制专业细盘对应行显隐。
     * 读的是 PaipanPrefs.major()，与「我的 → 排盘配置 → 细盘」开关共享同一份偏好。
     * 流日行本身还有「未选流月则隐藏」的业务逻辑，用 dayRowAllowed 统一叠加。
     */
    private fun applyFortuneRowVisibility() {
        binding.decadeRow.visibility =
            if (PaipanPrefs.major(this, "scroll_dayun")) View.VISIBLE else View.GONE
        binding.yearRow.visibility =
            if (PaipanPrefs.major(this, "scroll_year")) View.VISIBLE else View.GONE
        binding.monthRow.visibility =
            if (PaipanPrefs.major(this, "scroll_month")) View.VISIBLE else View.GONE
        // 流日：开关关闭时强制隐藏；开启时仍遵循「已选流月」的业务条件
        if (!PaipanPrefs.major(this, "scroll_day")) {
            binding.dayRow.visibility = View.GONE
        } else if (monthIndex >= 0) {
            binding.dayRow.visibility = View.VISIBLE
        }
        // 流时：开关开启 + 已选流日，二者都满足才显示（默认关闭）
        if (!PaipanPrefs.major(this, "scroll_time") || dayIndex < 0) {
            binding.timeRow.visibility = View.GONE
        } else {
            binding.timeRow.visibility = View.VISIBLE
        }
    }

    /** 基本信息：出生资料与五行个数 */



    /** 直接在命盘页修改出生时间，改完按新时间重排 */
    /** 顶栏「⋯」：换太极点 / 编辑出生时间 / 分享，与问真「更多」一致 */
    private fun showMoreMenu() {
        val items = mutableListOf("换太极点")
        if (taijiStem != null) items.add("回到日主立极")
        items.add("编辑出生时间")
        items.add("分享命盘")

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(AppColors.c(R.color.bazi_card))
                cornerRadius = 16.dp().toFloat()
            }
            setPadding(0, 4.dp(), 0, 4.dp())
        }
        items.forEachIndexed { index, label ->
            if (index > 0) {
                card.addView(View(this).apply {
                    setBackgroundColor(baziSep())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 1
                    ).apply { leftMargin = 18.dp(); rightMargin = 18.dp() }
                })
            }
            card.addView(TextView(this).apply {
                text = label
                textSize = 14.5f
                gravity = Gravity.CENTER
                setTextColor(baziInk())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 46.dp()
                )
                isClickable = true
                setOnClickListener {
                    dialog.dismiss()
                    when (label) {
                        "换太极点" -> {
                            taijiPicking = true
                            refreshTables()
                        }
                        "回到日主立极" -> resetTaiji()
                        "编辑出生时间" -> editBirthTime()
                        "分享命盘" -> shareRenderer.share()
                    }
                }
            })
        }
        dialog.setContentView(card)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0x00000000))
            setLayout(198.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
        dialog.show()
    }



    private fun editBirthTime() {
        val context = this
        // 问真风格三模式时间选择器：公历/农历/四柱，顶部实时四柱预览
        com.afterow.sanyaoyi.widgets.DateTimePickerDialog(context, birthTime) { newTime ->
            // 笔记跟着案例走：改了出生时间不算新案例，不新增一条笔记
            NoteStore.move(NoteStore.prefs(context), birthTime, newTime)
            startActivity(createIntent(context, newTime, if (gender == Gender.MAN) "男" else "女"))
            finish()
        }.show()
    }


    @Suppress("DEPRECATION")
    @Deprecated("兼容旧返回键")
    override fun onBackPressed() {
        if (hasNoteDraft()) confirmLeaveNotes() else super.onBackPressed()
    }

    /** 笔记时间标签：取当前选中的流年、流月、流日 */
    internal fun noteLabel(): String = vm.noteLabel()

    private fun bindNote() = noteController.bindNote()
    private fun saveNote() = noteController.saveNote()
    private fun exitNoteEditing() = noteController.exitNoteEditing()
    private fun hasNoteDraft(): Boolean = noteController.hasNoteDraft()
    private fun confirmLeaveNotes() = noteController.confirmLeaveNotes()

    internal fun zodiacOf(branch: String): String = BaziTextUtils.zodiacOf(branch)

    private fun zodiacRes(branch: String): Int = when (branch) {
        "子" -> R.drawable.zodiac_shu
        "丑" -> R.drawable.zodiac_niu
        "寅" -> R.drawable.zodiac_hu
        "卯" -> R.drawable.zodiac_tu
        "辰" -> R.drawable.zodiac_long
        "巳" -> R.drawable.zodiac_she
        "午" -> R.drawable.zodiac_ma
        "未" -> R.drawable.zodiac_yang
        "申" -> R.drawable.zodiac_hou
        "酉" -> R.drawable.zodiac_ji
        "戌" -> R.drawable.zodiac_gou
        else -> R.drawable.zodiac_zhu
    }

    internal fun constellationOf(month: Int, day: Int): String =
        BaziTextUtils.constellationOf(month, day)

    /** 虚岁按农历年计，周岁按生日是否已过 */
    internal fun ageText(): String = vm.ageText()

    /** 出生所处节气与下一个节气 */
    internal fun buildTermText(): String = vm.buildTermText()

    /** 神煞释义弹窗：逐条列出神煞名、吉凶分类与释义 */
    @JvmName("showShenShaDialog")
    internal fun showShenShaDialog(name: String) = ui.showShenShaDialog(name)

    /** 本命神煞总览：每条可点开详情 */
    internal fun showShenShaListDialog(names: List<String>) = ui.showShenShaListDialog(names)

    @JvmName("showShiShenDialog")
    internal fun showShiShenDialog(name: String) = ui.showShiShenDialog(name)

    /** 问真同款说明弹窗：居中标题、右上关闭、金色小节标题、底部免责声明 */
    private fun showInfoDialog(title: String, sections: List<Pair<String, String>>) =
        ui.showInfoDialog(title, sections)

    /** 八字页语义色：随系统/应用昼夜模式切换 */
    internal fun baziInk(): Int = ui.baziInk()
    internal fun baziInk2(): Int = ui.baziInk2()
    internal fun baziInk3(): Int = ui.baziInk3()
    internal fun baziSep(): Int = ui.baziSep()
    internal fun baziGold(): Int = ui.baziGold()
    internal fun baziFocusBg(): Int = ui.baziFocusBg()
    internal fun baziFocusStroke(): Int = ui.baziFocusStroke()
    internal fun baziGreen(): Int = ui.baziGreen()
    internal fun baziRed(): Int = ui.baziRed()
    internal fun elementColor(element: String): Int = ui.elementColor(element)

    internal fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()


    /** 起运文案：标签灰、数值暖褐、方向按五行色，「交运」单独一行 */
    private fun buildChildLimitText(
        childLimit: ChildLimit, direction: String, startTime: LocalDateTime
    ): CharSequence = ui.buildChildLimitText(childLimit, direction, startTime)

    /** 干支按五行着色，纳音保持灰色（withSound=false 时只出干支） */
    internal fun coloredSign(sixty: SixtyCycle, withSound: Boolean = true): CharSequence =
        ui.coloredSign(sixty, withSound)

    /** 司令：标签深灰，干按金褐色 */
    private fun buildCommanderText(commander: HeavenStem?): CharSequence =
        ui.buildCommanderText(commander)

    private fun buildFortunes() {
        val meta = vm.fortuneMeta()
        binding.childLimitText.text =
            buildChildLimitText(meta.childLimit, meta.direction, meta.startTime)
        binding.commanderText.text = buildCommanderText(meta.commander)
        binding.ageNowText.text = "${LocalDate.now().year - birthTime.year + 1}岁"

        // 大运/流年数据已在 computeAll 中算好，此处只做 UI 渲染
        val dayStem = eightChar.day.heavenStem
        val counts = vm.elementCounts().entries.joinToString("　") { (element, count) ->
            if (count == 0) "$element 缺" else "$element $count"
        }
        binding.elementText.text = "日主 ${dayStem.name}${dayStem.element.name}　$counts"

        binding.extraText.text = SpannableStringBuilder().apply {
            append("胎元 ")
            append(coloredSign(eightChar.fetalOrigin))
            append("　胎息 ")
            append(coloredSign(eightChar.fetalBreath))
            append("　命宫 ")
            append(coloredSign(eightChar.ownSign))
            append("　身宫 ")
            append(coloredSign(eightChar.bodySign))
        }

        rows.bindAll()
    }

    internal fun decadeIndexOfYear(year: Int): Int = vm.decadeIndexOfYear(year)

    // ---------------- 太极点（问真式：直接点命盘上的天干、藏干） ----------------

    private fun updateTaijiBar() {
        val stem = taijiStem
        binding.taijiState.text = when {
            taijiPicking -> "· 点击天干或藏干，切换太极点 ·"
            stem == null -> "十神以 日主 ${eightChar.day.heavenStem.name} 为准"
            else -> "太极点 ${stem.name} · 点命盘上的字可再换"
        }
        binding.taijiBar.visibility = if (taijiPicking) View.VISIBLE else View.GONE
        binding.taijiState.setTextColor(if (taijiPicking) baziInk3() else baziInk3())
        binding.taijiAction.text = when {
            taijiPicking -> "取消"
            stem == null -> "换太极点"
            else -> "回到日主"
        }
    }

    @JvmName("pickStem")
    internal fun pickStem(stem: HeavenStem) {
        taijiStem = stem
        // 与问真一致：选完仍停在挑选态，可继续点别的字，点「取消」才退出
        refreshTables()
    }

    private fun resetTaiji() {
        if (taijiStem == null) return
        taijiStem = null
        taijiPicking = false
        refreshTables()
    }

    /** 换太极点后整盘重刷：表格、大运/小运/流年/流月/流日的十神都跟着换基准 */
    private fun refreshTables() {
        updateTaijiBar()
        rows.refreshAll()
        when {
            tabIndex == 2 -> buildDetailTable()
            tabIndex == 1 -> buildBasicTable()
        }
    }

    private fun updateFetalSwitch() {
        val density = resources.displayMetrics.density
        binding.fetalToggleText.setTextColor(
            if (fetalBodyMode) AppColors.c(R.color.c_ede7d8) else baziInk3()
        )
        binding.fetalSwitch.setBackgroundResource(
            if (fetalBodyMode) R.drawable.bg_switch_track_on else R.drawable.bg_switch_track
        )
        val lp = binding.fetalThumb.layoutParams as FrameLayout.LayoutParams
        lp.gravity = Gravity.CENTER_VERTICAL or if (fetalBodyMode) Gravity.END else Gravity.START
        lp.marginStart = if (fetalBodyMode) 0 else (2 * density).toInt()
        lp.marginEnd = if (fetalBodyMode) (2 * density).toInt() else 0
        binding.fetalThumb.layoutParams = lp
        binding.fetalThumb.background = getDrawable(
            if (fetalBodyMode) R.drawable.bg_switch_thumb else R.drawable.bg_switch_thumb
        )
    }
}