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
    private lateinit var noteController: BaziNoteController

    /** 是否已经完成首次渲染；用于 onResume 时判断是否需要按最新排盘配置重绘表格 */
    private var hasRendered = false

    /** 上次渲染时的排盘配置签名，与 [PaipanPrefs.signature] 比对决定要不要重绘 */
    private var prefsSignature = 0

    /** 基本信息面板是否已构建（含 330dp 天体图，重建代价最大），构建过就复用 */
    private var infoPanelBuilt = false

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
    private var solarTime: SolarTime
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
    private var locationName: String
        get() = vm.locationName
        set(value) { vm.locationName = value }
    private var longitude: Double?
        get() = vm.longitude
        set(value) { vm.longitude = value }
    private var chartTime: LocalDateTime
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

    /** 大运行：起运前小运合并为 1 格，接在大运前面，同一行同一列表，点击按下标分流 */
    private val decadeAdapter = FortuneAdapter { position ->
        if (position < minorCellCount) selectMinor(0)
        else selectDecade(position - minorCellCount)
    }
    private val yearAdapter = FortuneAdapter { selectYear(it) }
    private val monthAdapter = FortuneAdapter { selectMonth(it) }
    private val dayAdapter = FortuneAdapter { selectDay(it) }
    private val hourAdapter = FortuneAdapter { selectHour(it) }

    /** 起运前小运合并后的格数：有小运则占 1 格，否则 0 */
    private val minorCellCount: Int get() = if (vm.minors.isEmpty()) 0 else 1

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
        binding.noteAiButton.setOnClickListener { openAiBaziReading() }
        binding.noteAiSaveButton.setOnClickListener { saveAiReadingToNote() }
        binding.moreButton.setOnClickListener { showMoreMenu() }
        binding.todayButton.setOnClickListener { jumpToToday() }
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

    private fun render() {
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
            isInfo -> if (!infoPanelBuilt) buildBasicInfo()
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
    private fun buildBasicInfo() {
        val panel = binding.basicInfoPanel
        panel.removeAllViews()

        // 数据已在 computeAll 中算好，此处只做绘制
        // 天体图：节气按「冬至 0°」基准（tyme4j term.index 即冬至起），并带出农历月与闰月标记
        val lunarDayObj = solarTime.lunarHour.lunarDay
        val lunarMonthObj = lunarDayObj.lunarMonth
        val chartView = NatalChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 330.dp()
            )
            setData(
                eightChar.day.earthBranch.name,
                eightChar.year.earthBranch.name,
                solarTime.term.index,
                lunarDayObj.day,
                lunarMonthObj.name,
                lunarMonthObj.month < 0
            )
        }
        panel.addView(chartView)

        // 文字锚点：公历 · 农历 · 年柱 · 日支，固定不随环旋转
        panel.addView(TextView(this).apply {
            text = String.format(
                "%d.%02d.%02d · %s%s · %s年 · 日支%s",
                chartTime.year, chartTime.monthValue, chartTime.dayOfMonth,
                lunarMonthObj.name, lunarDayObj.name,
                eightChar.year.name, eightChar.day.earthBranch.name
            )
            textSize = 11.5f
            setTextColor(baziInk2())
            letterSpacing = 0.02f
            gravity = Gravity.CENTER
            setPadding(0, 8.dp(), 0, 2.dp())
        })

        // 可折叠图例条：方向、统一记号与时间尺度
        val legendHead = TextView(this).apply {
            text = "图例 ▾　逆时针为正 · 年支 12 年/圈 · 节气 1 年/圈 · 日盘 1 日/格"
            textSize = 10f
            setTextColor(baziInk3())
            gravity = Gravity.CENTER
            setPadding(0, 2.dp(), 0, 8.dp())
            isClickable = true
        }
        val legendBody = TextView(this).apply {
            text = "外环年支　约 12 年/圈　每 30° ≈ 1 年　立春换年\n" +
                "中环节气　1 年/圈　每 15° ≈ 15 天　节气交接时刻更新\n" +
                "偏移日盘　1 日/格　子时换日\n" +
                "月相小弧　约 29.5 天/圈　每日更新\n" +
                "起点帽＝每环起点（立春 45°）；外扩双圈＝当前项；节气与岁星为文化示意模型"
            textSize = 10f
            setTextColor(baziInk3())
            setLineSpacing(3.dp().toFloat(), 1f)
            setPadding(0, 2.dp(), 0, 10.dp())
            visibility = View.GONE
        }
        legendHead.setOnClickListener {
            val show = legendBody.visibility != View.VISIBLE
            legendBody.visibility = if (show) View.VISIBLE else View.GONE
            legendHead.text = if (show) {
                "图例 ▴　逆时针为正 · 年支 12 年/圈 · 节气 1 年/圈 · 日盘 1 日/格"
            } else {
                "图例 ▾　逆时针为正 · 年支 12 年/圈 · 节气 1 年/圈 · 日盘 1 日/格"
            }
        }
        panel.addView(legendHead)
        panel.addView(legendBody)

        val lunarHour = solarTime.lunarHour
        val isMale = gender == Gender.MAN
        // 星宿：按农历日查二十八宿，index 每 7 宿为一象（东苍龙/北玄武/西白虎/南朱雀），与问真一致
        val star = lunarDayObj.getTwentyEightStar()
        val starSymbol = when (star.index / 7) {
            0 -> "东方苍龙"
            1 -> "北方玄武"
            2 -> "西方白虎"
            else -> "南方朱雀"
        }
        val starText = "${star.name}宿 $starSymbol"
        // 空亡：年柱旬空 + 日柱旬空（问真基本信息展示两者）
        val voidText = eightChar.year.extraEarthBranches.joinToString("") { it.name } +
            " " + eightChar.day.extraEarthBranches.joinToString("") { it.name }
        val rows: List<Pair<String, CharSequence>> = listOf(
            "性别" to (if (isMale) "男（乾造）" else "女（坤造）"),
            "公历" to String.format(
                "%d年%d月%d日 %02d:%02d",
                birthTime.year, birthTime.monthValue, birthTime.dayOfMonth,
                birthTime.hour, birthTime.minute
            ),
            "农历" to lunarHour.toString(),
            "出生地" to locationName,
            "真太阳时" to (longitude?.let { lon ->
                String.format(
                    "%02d:%02d:%02d（%+.0f 分钟）",
                    chartTime.hour, chartTime.minute, chartTime.second,
                    SolarCorrection.offsetMinutes(birthTime, lon)
                )
            } ?: "未校正（按北京时间）"),
            "生肖" to zodiacOf(eightChar.year.earthBranch.name),
            "星座" to constellationOf(birthTime.monthValue, birthTime.dayOfMonth),
            "星宿" to starText,
            "年龄" to ageText(),
            "节气" to buildTermText(),
            "四柱" to listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
                .joinToString(" ") { it.name },
            "胎息" to coloredSign(eightChar.fetalBreath),
            "胎元" to coloredSign(eightChar.fetalOrigin),
            "空亡" to voidText,
            "命宫" to coloredSign(eightChar.ownSign),
            "身宫" to coloredSign(eightChar.bodySign)
        )
        rows.forEach { (label, value) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = 34.dp()
            }
            row.addView(TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(baziInk3())
                layoutParams = LinearLayout.LayoutParams(64.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            row.addView(TextView(this).apply {
                text = value
                textSize = 13f
                setTextColor(baziInk())
            })
            if (label == "出生地") {
                row.addView(TextView(this).apply {
                    text = "选择 ›"
                    textSize = 12f
                    setTextColor(baziGreen())
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    )
                })
                row.setOnClickListener { chooseCity() }
            }
            panel.addView(row)
        }

        panel.addView(View(this).apply {
            setBackgroundColor(baziSep())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()
            ).apply {
                topMargin = 6.dp()
                bottomMargin = 6.dp()
            }
        })
        panel.addView(TextView(this).apply {
            text = "五行个数"
            textSize = 12f
            setTextColor(baziInk3())
        })

        val dayStem = eightChar.day.heavenStem
        val elements = mutableListOf<String>()
        listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour).forEach {
            elements += it.heavenStem.element.name
            elements += it.earthBranch.element.name
        }
        val order = listOf("木", "火", "土", "金", "水")
        val max = order.maxOf { element -> elements.count { it == element } }.coerceAtLeast(1)
        order.forEach { element ->
            val count = elements.count { it == element }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 28.dp()
                )
            }
            row.addView(TextView(this).apply {
                text = element
                textSize = 12f
                setTextColor(elementColor(element))
                layoutParams = LinearLayout.LayoutParams(22.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            val barBox = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            barBox.addView(View(this).apply {
                setBackgroundColor(elementColor(element))
                layoutParams = LinearLayout.LayoutParams(0, 9.dp(), count.toFloat().coerceAtLeast(0.15f))
            })
            barBox.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 9.dp(), (max - count).toFloat())
            })
            row.addView(barBox)
            row.addView(TextView(this).apply {
                text = if (count == 0) "缺" else "$count 个"
                textSize = 11f
                setTextColor(baziInk3())
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(48.dp(), LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            panel.addView(row)
        }
        // 五行旺衰：当令者旺、我生者相、生我者休、克我者囚、我克者死
        val monthElement = eightChar.month.earthBranch.element.name
        val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
        val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")
        val wangShuai = SpannableStringBuilder()
        order.forEachIndexed { index, element ->
            if (index > 0) wangShuai.append("　")
            val state = when {
                element == monthElement -> "旺"
                generates[monthElement] == element -> "相"
                generates[element] == monthElement -> "休"
                controls[element] == monthElement -> "囚"
                else -> "死"
            }
            val start = wangShuai.length
            wangShuai.append("$element$state")
            wangShuai.setSpan(
                ForegroundColorSpan(elementColor(element)), start, wangShuai.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // 排盘配置「旺相休囚死」开关控制此行是否显示
        if (PaipanPrefs.major(this, "prosperity_decline")) {
            panel.addView(TextView(this).apply {
                text = wangShuai
                textSize = 12f
                setTextColor(baziInk2())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 8.dp() }
            })
        }

        panel.addView(TextView(this).apply {
            text = "日主 ${dayStem.name}${dayStem.element.name}"
            textSize = 12f
            setTextColor(baziInk2())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 6.dp() }
        })

        // 命中神煞总览：吉神与凶煞分组，点开看释义
        val allShenSha = ShenSha.calculate(eightChar, gender == Gender.MAN).flatten().distinct()
        if (allShenSha.isNotEmpty()) {
            panel.addView(View(this).apply {
                setBackgroundColor(baziSep())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1.dp()
                ).apply {
                    topMargin = 12.dp()
                    bottomMargin = 10.dp()
                }
            })
            val ji = allShenSha.filter { ShenSha.kindOf(it) == "吉神" }
            val xiong = allShenSha.filter { ShenSha.kindOf(it) == "凶煞" }
            val neutral = allShenSha.filter { ShenSha.kindOf(it) == "中性" }

            fun addGroup(title: String, names: List<String>, color: Int) {
                if (names.isEmpty()) return
                panel.addView(TextView(this).apply {
                    text = "$title ${names.size}"
                    textSize = 12f
                    setTextColor(baziInk3())
                })
                val flow = FlowLayout(this).apply {
                    horizontalGap = 12.dp()
                    verticalGap = 5.dp()
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp() }
                }
                names.forEach { name ->
                    flow.addView(TextView(this).apply {
                        text = name
                        textSize = 12f
                        setTextColor(color)
                        setPadding(0, 2.dp(), 0, 2.dp())
                        setOnClickListener { showShenShaDialog(name) }
                    })
                }
                panel.addView(flow)
            }

            addGroup("吉神", ji, baziRed())
            addGroup("凶煞", xiong, baziInk2())
            addGroup("中性", neutral, AppColors.c(R.color.c_8d6e2f))
            panel.addView(TextView(this).apply {
                text = "点此查看全部释义 ›"
                textSize = 12f
                setTextColor(baziGreen())
                setPadding(0, 8.dp(), 0, 0)
                setOnClickListener { showShenShaListDialog(allShenSha) }
            })
        }
        infoPanelBuilt = true
    }

    private fun chooseCity() {
        val names = mutableListOf("不校正（北京时间）")
        names += SolarCorrection.cities.map { it.first }
        val checked = names.indexOf(locationName).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("出生地")
            .setSingleChoiceItems(names.toTypedArray(), checked) { dialog, which ->
                if (which == 0) {
                    locationName = names[0]
                    longitude = null
                } else {
                    val city = SolarCorrection.cities[which - 1]
                    locationName = city.first
                    longitude = city.second
                }
                getSharedPreferences(PREF, MODE_PRIVATE).edit()
                    .putString(KEY_CITY, locationName)
                    .putString(KEY_LONGITUDE, longitude?.toString())
                    .apply()
                dialog.dismiss()
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 把当前页的命盘内容画成长图并分享 */
    /** 分享长图顶部摘要：标题、四柱干支、造别与旺衰概览 */
    private fun drawShareHeader(
        canvas: Canvas,
        width: Int,
        height: Int,
        density: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fillHeaderBackground(canvas, width, height, paint)

        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.c(R.color.c_ffffff)
            textSize = 21 * density
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
        }
        canvas.drawText("八字命盘", 20 * density, 33 * density, title)

        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.c(R.color.c_d9c79a)
            textSize = 12.5f * density
        }
        val pillars = listOf(
            eightChar.year.name, eightChar.month.name,
            eightChar.day.name, eightChar.hour.name
        ).joinToString("  ")
        canvas.drawText(pillars, 20 * density, 55 * density, sub)

        val meta = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.c(R.color.c_a8bbb0)
            textSize = 11f * density
        }
        val zao = if (gender == Gender.MAN) "乾造" else "坤造"
        val elementText = binding.elementText.text?.toString()?.replace("\n", " ")?.trim().orEmpty()
        val line = if (elementText.isEmpty()) {
            "$zao · ${birthTime.year}-${birthTime.monthValue}-${birthTime.dayOfMonth}"
        } else {
            "$zao · 五行 $elementText"
        }
        canvas.drawText(line, 20 * density, 73 * density, meta)
    }

    private fun fillHeaderBackground(
        canvas: Canvas,
        width: Int,
        height: Int,
        paint: Paint
    ) {
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(AppColors.c(R.color.c_2e3b33), AppColors.c(R.color.c_3f5147)),
            null, TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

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
                        "分享命盘" -> shareChart()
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

    /** 组装当前命盘的结构化数据，AI 解读结果直接填入断事笔记内嵌的可编辑框 */
    private fun openAiBaziReading() {
        val cfg = com.afterow.sanyaoyi.data.AiConfig.get(applicationContext)
        if (!cfg.isValid) {
            binding.noteAiPanel.visibility = View.VISIBLE
            binding.noteAiStatus.text = "尚未配置 API Key，请到「我的 → AI 解读设置」填写"
            return
        }
        val dayStem = baseStem
        // 四柱 + 每柱天干十神 / 地支本气十神（复用分享图的组装逻辑）
        val pillarParts = eightChar.let { ec ->
            listOf(ec.year, ec.month, ec.day, ec.hour).map { p ->
                val stemStar = dayStem.getTenStar(p.heavenStem).name
                val branchStar = p.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                    ?.let { dayStem.getTenStar(it).name } ?: ""
                "${p.heavenStem.name}${p.earthBranch.name}（$stemStar${if (branchStar.isNotBlank()) "/$branchStar" else ""}）"
            }
        }
        val pillarsText = pillarParts.joinToString("  ")
        val elementText = binding.elementText.text?.toString()?.trim().orEmpty()
        val dayMasterText = "${dayStem.name}${dayStem.element.name}"
        val shenShaText = shenShaColumns.flatten().distinct().take(12).joinToString("、")
        val decadeText = if (decades.indices.contains(decadeIndex)) {
            decades[decadeIndex].sixtyCycle.name
        } else ""
        val flowYearObj = years.getOrNull(yearIndex)
        val flowYearText = flowYearObj?.let { "${it.year}年 ${it.sixtyCycle.name}" } ?: ""
        // 当前选中的流月：节气 + 干支 + 天干十神/地支藏干十神
        val flowMonthText = flowYearObj?.months?.getOrNull(monthIndex)?.let { m ->
            val stemStar = dayStem.getTenStar(m.sixtyCycle.heavenStem).name
            val branchStar = m.sixtyCycle.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                ?.let { dayStem.getTenStar(it).name } ?: ""
            "${TERMS.getOrElse(monthIndex) { "" }} ${m.sixtyCycle.name}（$stemStar${if (branchStar.isNotBlank()) "/$branchStar" else ""}）"
        } ?: ""
        val genderText = if (gender == com.tyme.enums.Gender.MAN) "男" else "女"
        val birthText = birthTime.format(java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm"))
        val noteText = binding.noteInput.text?.toString()?.trim().orEmpty()

        val prompt = com.afterow.sanyaoyi.data.AiPrompts.buildBaziPrompt(
            gender = genderText,
            birth = birthText,
            pillarsText = pillarsText,
            dayMaster = dayMasterText,
            tenGods = "", // 十神已随每柱标注
            elements = elementText,
            shenSha = shenShaText,
            fortune = decadeText,
            flowYear = flowYearText,
            flowMonth = flowMonthText,
            note = noteText
        )
        // 选择本次使用的提示词版本（默认高亮设置页指定的版本）
        com.afterow.sanyaoyi.AiVersionPicker.show(this, com.afterow.sanyaoyi.data.AiPrompts.KIND_BAZI, prompt) { versionId, versionName ->
            val resolved = com.afterow.sanyaoyi.data.AiPrompts.resolve(
                applicationContext, com.afterow.sanyaoyi.data.AiPrompts.KIND_BAZI, versionId
            )
            // 显示 AI 区并置加载态，解读结果流式回填到可编辑框（不弹浮窗）
            binding.noteAiPanel.visibility = View.VISIBLE
            binding.noteAiInput.isEnabled = false
            binding.noteAiInput.setText("")
            binding.noteAiStatus.text = "AI 解读中…（$versionName）"
            val throttle = StreamThrottle { full ->
                binding.noteAiInput.setText(
                    com.afterow.sanyaoyi.data.AiPrompts.formatAnswer(full)
                )
            }
            lifecycleScope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        com.afterow.sanyaoyi.data.AiClient.chatStream(
                            cfg, resolved.system, prompt
                        ) { chunk -> throttle.append(chunk) }
                    }
                }
                // 主线程落地最终全文（取消待执行的节流刷新，避免末尾文本丢失）
                throttle.finish()
                result.fold(
                    onSuccess = {
                        binding.noteAiInput.isEnabled = true
                        binding.noteAiStatus.text = "已生成 · $versionName，可修改后点「存入笔记」"
                    },
                    onFailure = { e ->
                        binding.noteAiInput.isEnabled = true
                        binding.noteAiStatus.text = "解读失败：${e.message ?: "请稍后重试"}"
                    }
                )
            }
        }
    }

    /** 把 AI 解读框（可编辑）的内容作为一条笔记存入本案，进「我的案例」 */
    private fun saveAiReadingToNote() {
        val text = binding.noteAiInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            Toast.makeText(this, "还没有解读内容", Toast.LENGTH_SHORT).show()
            return
        }
        noteController.saveEntry("AI 解读", text)
        binding.noteAiStatus.text = "已存入笔记"
        Toast.makeText(this, "已存入断事笔记", Toast.LENGTH_SHORT).show()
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

    private fun shareChart() {
        val content = binding.chartContent
        if (content.width <= 0 || content.height <= 0) return
        // 只截到最后一个子视图底部，避免 fillViewport 造成的空白
        var lastBottom = 0
        for (index in 0 until content.childCount) {
            val child = content.getChildAt(index)
            if (child.visibility == View.VISIBLE) lastBottom = maxOf(lastBottom, child.bottom)
        }
        if (lastBottom <= 0) lastBottom = content.height
        val captureHeight = (lastBottom + 12 * resources.displayMetrics.density)
            .toInt().coerceAtMost(content.height).coerceAtLeast(1)
        val density = resources.displayMetrics.density
        val headerHeight = (84 * density).toInt()
        val bitmap = Bitmap.createBitmap(
            content.width, captureHeight + headerHeight,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(baziSep())
        drawShareHeader(canvas, content.width, headerHeight, density)
        canvas.save()
        canvas.translate(0f, headerHeight.toFloat())
        // 分享出去的是静态长图：绘制时临时隐藏开关/按钮等交互控件的外观，
        // 否则系统图片编辑器打开时会看到"看起来能点其实点不动"的假控件。
        // 用 INVISIBLE 保留占位，绘制后立即恢复，不影响屏幕上的真实页面。
        val chromeViews = listOfNotNull(
            binding.fetalToggle, binding.instantButton,
            binding.taijiBar, binding.todayButton
        )
        val originalVisibility = chromeViews.map { it.visibility }
        chromeViews.forEach { it.visibility = View.INVISIBLE }
        try {
            content.draw(canvas)
        } finally {
            chromeViews.forEachIndexed { i, v -> v.visibility = originalVisibility[i] }
        }
        canvas.restore()
        // 每次用新文件名，避免系统图片编辑器/查看器缓存到上一次的旧图
        val file = File(cacheDir, "bazi_chart_${System.currentTimeMillis()}.png")
        runCatching {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // 组装水墨风格所需的真实排盘数据：每柱「干|支|天干十神|地支本气十神」
            val dayStem = baseStem
            val pillarData = listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
                .joinToString(";") { p ->
                    val stemStar = dayStem.getTenStar(p.heavenStem).name
                    val branchStar = p.earthBranch.hideHeavenStems.firstOrNull()?.heavenStem
                        ?.let { dayStem.getTenStar(it).name } ?: ""
                    "${p.heavenStem.name}|${p.earthBranch.name}|$stemStar|$branchStar"
                }
            val termName = runCatching { vm.birthTermName() }.getOrDefault("立春")
            // 先进入内置预览页：用户看清长图后再决定保存相册或系统分享，
            // 返回可直接回八字页，不会卡在系统的孤立图片编辑器里。
            startActivity(BaziSharePreviewActivity.createIntent(this, file.absolutePath, pillarData, termName))
        }.onFailure {
            Toast.makeText(this, "生成图片失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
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

    private fun zodiacOf(branch: String): String = BaziTextUtils.zodiacOf(branch)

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

    private fun constellationOf(month: Int, day: Int): String =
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
    private fun coloredSign(sixty: SixtyCycle, withSound: Boolean = true): CharSequence =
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

        bindDecades()
    }

    internal fun decadeIndexOfYear(year: Int): Int = vm.decadeIndexOfYear(year)

    /** 今：把大运/流年/流月/流日全部定位到今天 */
    private fun jumpToToday() {
        val today = LocalDate.now()
        val yearPos = years.indexOfFirst { it.year == today.year }
        if (yearPos >= 0) {
            if (yearPos != yearIndex) selectYear(yearPos)
            binding.yearList.scrollToPosition(yearPos)
        }
        val year = years.getOrNull(yearIndex) ?: return
        val monthPos = year.months.indexOfFirst { month ->
            month.days.any {
                it.solarDay.month == today.monthValue && it.solarDay.day == today.dayOfMonth
            }
        }
        if (monthPos >= 0) selectMonth(monthPos) else bindMonths(resetSelection = true)
        val dayPos = days.indexOfFirst {
            it.solarDay.month == today.monthValue && it.solarDay.day == today.dayOfMonth
        }
        if (dayPos >= 0) selectDay(dayPos)
        if (tabIndex == 2) buildDetailTable()
    }

    /** 大运行：小运（起运前逐年）接在大运前面，同一行同一列表 */
    private fun bindDecades() {
        submitDecades()
        submitYears()
        bindMonths(resetSelection = true)
    }

    /**
     * 大运卡片列表 = 小运卡（起运前整体合成 1 格，样式同大运）+ 十步大运卡，共用一行，和问真一致。
     * 小运卡顶部为起运前岁数范围，干支取起运前第一柱；选中位置用 [decadeListSelection] 统一映射。
     */
    private fun submitDecades() {
        val stem = baseStem
        val minorCards = if (minorCellCount == 0) emptyList() else {
            val first = minors.first()
            listOf(
                FortuneCard(
                    top = "小运\n1~${minors.size}岁",
                    main = first.name,
                    bottom = tenStarShort(stem.getTenStar(first.heavenStem).name),
                    element = first.heavenStem.element.name,
                    branchStar = branchStarShort(first.earthBranch, stem),
                    stage = stem.getTerrain(first.earthBranch).name
                )
            )
        }
        val decadeCards = decades.map { decade ->
            FortuneCard(
                top = "${decade.startSixtyCycleYear.year}\n${decade.startAge}~${decade.startAge + 9}岁",
                main = decade.sixtyCycle.name,
                bottom = tenStarShort(stem.getTenStar(decade.sixtyCycle.heavenStem).name),
                element = decade.sixtyCycle.heavenStem.element.name,
                branchStar = branchStarShort(decade.sixtyCycle.earthBranch, stem),
                stage = stem.getTerrain(decade.sixtyCycle.earthBranch).name
            )
        }
        val cards = minorCards + decadeCards
        val selected = when {
            decadeListSelection in cards.indices -> decadeListSelection
            minorCellCount > 0 && !vm.hasStartedFortune() -> 0
            else -> (minorCellCount + decadeIndex).coerceIn(0, cards.lastIndex)
        }
        decadeListSelection = selected
        binding.decadeList.adapter = decadeAdapter
        decadeAdapter.submit(cards, selected)
    }

    /** 点击大运卡（已扣除小运偏移） */
    private fun selectDecade(index: Int) {
        decadeIndex = index
        decadeListSelection = minorCellCount + index
        submitDecades()
        val decade = decades.getOrNull(index)
        val today = LocalDate.now().year
        yearIndex = when {
            decade == null -> yearIndex
            today in decade.startSixtyCycleYear.year..decade.endSixtyCycleYear.year ->
                years.indexOfFirst { it.year == today }.coerceAtLeast(0)
            else -> years.indexOfFirst { it.year == decade.startSixtyCycleYear.year }
                .coerceAtLeast(0)
        }
        submitYears()
        bindMonths(resetSelection = true)
        binding.decadeList.scrollToPosition(decadeListSelection)
        binding.yearList.scrollToPosition(yearIndex)
        onFortuneChanged()
    }

    private fun submitYears() {
        val stem = baseStem
        val cards = years.map { year ->
            FortuneCard(
                top = if (year.year < birthTime.year) "${year.year}\n出生前"
                else "${year.year}\n${year.year - birthTime.year + 1}岁",
                main = year.sixtyCycle.name,
                bottom = tenStarShort(stem.getTenStar(year.sixtyCycle.heavenStem).name),
                element = year.sixtyCycle.heavenStem.element.name,
                branchStar = branchStarShort(year.sixtyCycle.earthBranch, stem),
                stage = stem.getTerrain(year.sixtyCycle.earthBranch).name
            )
        }
        binding.yearList.adapter = yearAdapter
        yearAdapter.submit(cards, yearIndex)
        binding.yearList.scrollToPosition(yearIndex)
    }

    private fun selectYear(index: Int) {
        yearIndex = index
        val target = years.getOrNull(index)?.let { decadeIndexOfYear(it.year) } ?: -1
        if (target >= 0 && target != decadeIndex) {
            decadeIndex = target
            decadeListSelection = minorCellCount + target
            submitDecades()
            binding.decadeList.scrollToPosition(decadeListSelection)
        }
        submitYears()
        bindMonths(resetSelection = true)
        binding.yearList.scrollToPosition(index)
        onFortuneChanged()
    }

    /** 运程选中变化后，太极点提示与基本命盘需要跟着刷新 */
    private fun onFortuneChanged() {
        if (taijiStem != null || taijiPicking) {
            updateTaijiBar()
            if (tabIndex == 1) buildBasicTable()
        }
    }

    /** 点击小运卡（大运行首格，起运前整体合成一格）：仅高亮，不联动流年 */
    private fun selectMinor(index: Int) {
        minorIndex = index
        decadeListSelection = index
        submitDecades()
        binding.decadeList.scrollToPosition(index)
    }

    /** 流日：所选流月内的每一天 */
    private fun bindDays() {
        val year = years.getOrNull(yearIndex) ?: return
        if (monthIndex < 0) {
            days = emptyList()
            hours = emptyList()
            hourIndex = -1
            binding.dayRow.visibility = View.GONE
            binding.timeRow.visibility = View.GONE
            return
        }
        if (!PaipanPrefs.major(this, "scroll_day")) {
            binding.dayRow.visibility = View.GONE
            hours = emptyList()
            hourIndex = -1
            binding.timeRow.visibility = View.GONE
        }
        val month = year.months.getOrNull(monthIndex) ?: return
        days = month.days
        val today = LocalDate.now()
        dayIndex = days.indexOfFirst {
            it.solarDay.month == today.monthValue && it.solarDay.day == today.dayOfMonth
        }.coerceAtLeast(0)
        submitDays()
        // 流时：随所选流日联动，取该流日的 12 时辰
        bindHours()
    }

    /** 流时：所选流日内的 12 时辰，跟随流日联动 */
    private fun bindHours() {
        val day = days.getOrNull(dayIndex)
        if (day == null || !PaipanPrefs.major(this, "scroll_time")) {
            hours = emptyList()
            hourIndex = -1
            binding.timeRow.visibility = View.GONE
            return
        }
        hours = day.getHours()
        // 默认定位到当前时辰（落在该流日时取 index，否则取 0）
        val nowHour = LocalTime.now().hour
        hourIndex = ((nowHour + 1) / 2) % 12
        if (!hours.indices.contains(hourIndex)) hourIndex = 0
        submitHours()
        binding.timeRow.visibility = View.VISIBLE
    }

    private fun submitDays() {
        val stem = baseStem
        val cards = days.map { day ->
            FortuneCard(
                top = "${day.solarDay.month}/${day.solarDay.day}\n日",
                main = day.sixtyCycle.name,
                bottom = tenStarShort(stem.getTenStar(day.sixtyCycle.heavenStem).name),
                element = day.sixtyCycle.heavenStem.element.name,
                branchStar = branchStarShort(day.sixtyCycle.earthBranch, stem)
            )
        }
        binding.dayList.adapter = dayAdapter
        dayAdapter.submit(cards, dayIndex)
    }

    private fun selectDay(index: Int) {
        dayIndex = index
        submitDays()
        bindHours()   // 流时随流日联动
        if (tabIndex == 2) buildDetailTable()
        binding.dayList.scrollToPosition(index)
    }

    private fun submitHours() {
        val stem = baseStem
        val cards = hours.map { hour ->
            val cycle = hour.sixtyCycle
            FortuneCard(
                top = "${cycle.earthBranch.name}\n时",
                main = cycle.name,
                bottom = tenStarShort(stem.getTenStar(cycle.heavenStem).name),
                element = cycle.heavenStem.element.name,
                branchStar = branchStarShort(cycle.earthBranch, stem)
            )
        }
        binding.timeList.adapter = hourAdapter
        hourAdapter.submit(cards, hourIndex)
    }

    private fun selectHour(index: Int) {
        hourIndex = index
        submitHours()
        if (tabIndex == 2) buildDetailTable()
        binding.timeList.scrollToPosition(index)
    }

    private fun selectMonth(index: Int) {
        monthIndex = index
        binding.dayRow.visibility =
            if (PaipanPrefs.major(this, "scroll_day")) View.VISIBLE else View.GONE
        submitMonths()
        bindDays()
        if (tabIndex == 2) buildDetailTable()
        binding.monthList.scrollToPosition(index)
    }

    private fun bindMonths(resetSelection: Boolean = false) {
        if (years.getOrNull(yearIndex) == null) return
        if (resetSelection) {
            // 默认只选到流年，流月不选中，流日整排隐藏
            monthIndex = -1
            dayIndex = -1
            days = emptyList()
            hours = emptyList()
            hourIndex = -1
            binding.dayRow.visibility = View.GONE
            binding.timeRow.visibility = View.GONE
        }
        submitMonths()
        bindDays()
    }

    private fun submitMonths() {
        val year = years.getOrNull(yearIndex) ?: return
        val stem = baseStem
        val cards = year.months.mapIndexed { index, month ->
            FortuneCard(
                top = TERMS.getOrElse(index) { "" } + "\n" +
                    (month.days.firstOrNull()?.let { "${it.solarDay.month}/${it.solarDay.day}" } ?: ""),
                main = month.sixtyCycle.name,
                bottom = tenStarShort(stem.getTenStar(month.sixtyCycle.heavenStem).name),
                element = month.sixtyCycle.heavenStem.element.name,
                branchStar = branchStarShort(month.sixtyCycle.earthBranch, stem)
            )
        }
        binding.monthList.adapter = monthAdapter
        monthAdapter.submit(cards, monthIndex)
        if (monthIndex >= 0) binding.monthList.scrollToPosition(monthIndex)
    }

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
        submitDecades()
        submitYears()
        submitMonths()
        submitDays()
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