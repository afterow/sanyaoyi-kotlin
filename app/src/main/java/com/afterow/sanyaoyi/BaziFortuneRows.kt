package com.afterow.sanyaoyi

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.afterow.sanyaoyi.bazi.FortuneAdapter
import com.afterow.sanyaoyi.bazi.FortuneCard
import com.afterow.sanyaoyi.bazi.FortuneTimelineView
import com.afterow.sanyaoyi.databinding.ActivityBaziBinding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.utils.SolarCorrection
import java.time.LocalDate
import java.time.LocalTime

/**
 * 八字页「大运 / 流年 / 流月 / 流日 / 流时」五排横向卡片列表的渲染与联动。
 *
 * 从 [BaziActivity] 抽出的独立职责：只负责把 ViewModel 里算好的运程数据铺成卡片、
 * 维护各排的选中下标与相互联动（选大运→定位流年→重绑流月…），以及「今」按钮的定位。
 * 表格重绘（基本命盘/专业细盘）与太极点提示不属于这里，通过 [onTablesDirty] 回调交回宿主。
 *
 * 五排的下标与数据本身仍存在 [BaziViewModel]，本类只读写、不持有副本，
 * 因此细盘等其他页面读取下标时行为不变。
 */
internal class BaziFortuneRows(
    private val host: BaziActivity,
    private val vm: BaziViewModel,
    private val binding: ActivityBaziBinding
) {

    /** 选中变化后需要重绘表格（细盘看当下流运） */
    var onTablesDirty: () -> Unit = {}

    /** 选中变化后需要刷新太极点提示与基本命盘 */
    var onFortuneChanged: () -> Unit = {}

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

    init {
        // 时间轴节点被点中或拖过时，走与大运卡片相同的选中链路（同步流年并重绘细盘）
        binding.decadeTimeline.onPick = { index -> selectDecade(index) }
        // 时间轴的格宽取大运卡片的实测宽度，干支才能正对卡片；轴总宽随之可能超出屏宽，
        // 所以外面套了一层 HorizontalScrollView，滚动位置与大运行同步
        binding.decadeList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                binding.decadeTimelineScroll.scrollTo(rv.computeHorizontalScrollOffset(), 0)
            }
        })
        binding.decadeTimelineScroll.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            syncTimelineCellWidth()
        }
    }

    /**
     * 单格宽直接取大运卡片的实际宽度——卡片宽是适配器在自己 onBind 时按当时的列表宽算的，
     * 与「列表宽 / 10」未必逐像素相等，用同一份实测值才能让干支正对卡片。
     */
    private fun syncTimelineCellWidth() {
        val cardWidth = binding.decadeList.getChildAt(0)?.width?.takeIf { it > 0 }
        val viewport = binding.decadeTimelineScroll.width.takeIf { it > 0 } ?: binding.decadeList.width
        val fallback = if (viewport > 0) viewport / FortuneAdapter.VISIBLE_CARDS else 0
        val cell = cardWidth ?: fallback
        if (cell > 0) binding.decadeTimeline.cellWidthPx = cell
        binding.decadeTimelineScroll.scrollTo(binding.decadeList.computeHorizontalScrollOffset(), 0)
    }

    /** 首次铺排：大运 → 流年 → 流月（流月默认不选中） */
    fun bindAll() {
        submitDecades()
        submitYears()
        bindMonths(resetSelection = true)
    }

    /** 全部重铺（换太极点后十神基准变了） */
    fun refreshAll() {
        submitDecades()
        submitYears()
        submitMonths()
        submitDays()
    }

    /** 今：把大运/流年/流月/流日全部定位到今天 */
    fun jumpToToday() {
        val today = LocalDate.now()
        val yearPos = vm.years.indexOfFirst { it.year == today.year }
        if (yearPos >= 0) {
            if (yearPos != vm.yearIndex) selectYear(yearPos)
            binding.yearList.scrollToPosition(yearPos)
        }
        val year = vm.years.getOrNull(vm.yearIndex) ?: return
        val monthPos = year.months.indexOfFirst { month ->
            month.days.any {
                it.solarDay.month == today.monthValue && it.solarDay.day == today.dayOfMonth
            }
        }
        if (monthPos >= 0) selectMonth(monthPos) else bindMonths(resetSelection = true)
        val dayPos = vm.days.indexOfFirst {
            it.solarDay.month == today.monthValue && it.solarDay.day == today.dayOfMonth
        }
        if (dayPos >= 0) selectDay(dayPos)
        onTablesDirty()
    }

    /**
     * 大运卡片列表 = 小运卡（起运前整体合成 1 格，样式同大运）+ 十步大运卡，共用一行，和问真一致。
     * 小运卡顶部为起运前岁数范围，干支取起运前第一柱；选中位置用 decadeListSelection 统一映射。
     */
    private fun submitDecades() {
        val stem = vm.baseStem
        val minorCards = if (minorCellCount == 0) emptyList() else {
            val first = vm.minors.first()
            listOf(
                FortuneCard(
                    top = "小运\n1~${vm.minors.size}岁",
                    main = first.name,
                    bottom = host.tenStarShort(stem.getTenStar(first.heavenStem).name),
                    element = first.heavenStem.element.name,
                    branchStar = host.branchStarShort(first.earthBranch, stem),
                    stage = stem.getTerrain(first.earthBranch).name
                )
            )
        }
        val decadeCards = vm.decades.map { decade ->
            FortuneCard(
                top = "${decade.startSixtyCycleYear.year}\n${decade.startAge}~${decade.startAge + 9}岁",
                main = decade.sixtyCycle.name,
                bottom = host.tenStarShort(stem.getTenStar(decade.sixtyCycle.heavenStem).name),
                element = decade.sixtyCycle.heavenStem.element.name,
                branchStar = host.branchStarShort(decade.sixtyCycle.earthBranch, stem),
                stage = stem.getTerrain(decade.sixtyCycle.earthBranch).name
            )
        }
        val cards = minorCards + decadeCards
        val selected = when {
            vm.decadeListSelection in cards.indices -> vm.decadeListSelection
            minorCellCount > 0 && !vm.hasStartedFortune() -> 0
            else -> (minorCellCount + vm.decadeIndex).coerceIn(0, cards.lastIndex)
        }
        vm.decadeListSelection = selected
        binding.decadeList.adapter = decadeAdapter
        decadeAdapter.submit(cards, selected)
        submitTimeline()
        // 卡片宽度要等这一帧布局完才知道，回主线程再对一次轴宽
        binding.decadeTimeline.post { syncTimelineCellWidth() }
    }

    /** 大运时间轴：十步大运 + 一枚会随所选流年移动的当前点（左侧给「小运」留格对齐卡片） */
    private fun submitTimeline() {
        val timelineNodes = vm.decades.map { decade ->
            FortuneTimelineView.Node(
                gz = decade.sixtyCycle.name,
                year = decade.startSixtyCycleYear.year,
                age = decade.startAge
            )
        }
        binding.decadeTimeline.bind(
            timelineNodes,
            vm.decadeIndex,
            vm.years.getOrNull(vm.yearIndex)?.year ?: -1,
            host.baziInk(),
            host.baziInk2(),
            host.baziInk3(),
            host.baziSep(),
            host.baziGold(),
            // 大运行最前面有一格小运时，轴左边同样让出一格，干支才对得上卡片
            minorCellCount
        )
        syncTimelineCellWidth()
    }

    /** 点击大运卡（已扣除小运偏移） */
    private fun selectDecade(index: Int) {
        vm.decadeIndex = index
        vm.decadeListSelection = minorCellCount + index
        submitDecades()
        val decade = vm.decades.getOrNull(index)
        val today = LocalDate.now().year
        vm.yearIndex = when {
            decade == null -> vm.yearIndex
            today in decade.startSixtyCycleYear.year..decade.endSixtyCycleYear.year ->
                vm.years.indexOfFirst { it.year == today }.coerceAtLeast(0)
            else -> vm.years.indexOfFirst { it.year == decade.startSixtyCycleYear.year }
                .coerceAtLeast(0)
        }
        submitYears()
        bindMonths(resetSelection = true)
        binding.decadeList.scrollToPosition(vm.decadeListSelection)
        binding.yearList.scrollToPosition(vm.yearIndex)
        onFortuneChanged()
    }

    private fun submitYears() {
        val stem = vm.baseStem
        val cards = vm.years.map { year ->
            FortuneCard(
                top = if (year.year < vm.birthTime.year) "${year.year}\n出生前"
                else "${year.year}\n${year.year - vm.birthTime.year + 1}岁",
                main = year.sixtyCycle.name,
                bottom = host.tenStarShort(stem.getTenStar(year.sixtyCycle.heavenStem).name),
                element = year.sixtyCycle.heavenStem.element.name,
                branchStar = host.branchStarShort(year.sixtyCycle.earthBranch, stem),
                stage = stem.getTerrain(year.sixtyCycle.earthBranch).name
            )
        }
        binding.yearList.adapter = yearAdapter
        yearAdapter.submit(cards, vm.yearIndex)
        binding.yearList.scrollToPosition(vm.yearIndex)
        // 流年变了，轴上那枚金点要跟着在该步十年里挪位置
        submitTimeline()
    }

    private fun selectYear(index: Int) {
        vm.yearIndex = index
        val target = vm.years.getOrNull(index)?.let { vm.decadeIndexOfYear(it.year) } ?: -1
        if (target >= 0 && target != vm.decadeIndex) {
            vm.decadeIndex = target
            vm.decadeListSelection = minorCellCount + target
            submitDecades()
            binding.decadeList.scrollToPosition(vm.decadeListSelection)
        }
        submitYears()
        bindMonths(resetSelection = true)
        binding.yearList.scrollToPosition(index)
        onFortuneChanged()
    }

    /** 点击小运卡（大运行首格，起运前整体合成一格）：仅高亮，不联动流年 */
    private fun selectMinor(index: Int) {
        vm.minorIndex = index
        vm.decadeListSelection = index
        submitDecades()
        binding.decadeList.scrollToPosition(index)
    }

    /** 流日：所选流月内的每一天 */
    private fun bindDays() {
        val year = vm.years.getOrNull(vm.yearIndex) ?: return
        if (vm.monthIndex < 0) {
            vm.days = emptyList()
            vm.hours = emptyList()
            vm.hourIndex = -1
            binding.dayRow.visibility = View.GONE
            binding.timeRow.visibility = View.GONE
            return
        }
        if (!PaipanPrefs.major(host, "scroll_day")) {
            binding.dayRow.visibility = View.GONE
            vm.hours = emptyList()
            vm.hourIndex = -1
            binding.timeRow.visibility = View.GONE
        }
        val month = year.months.getOrNull(vm.monthIndex) ?: return
        vm.days = month.days
        val today = LocalDate.now()
        vm.dayIndex = vm.days.indexOfFirst {
            it.solarDay.month == today.monthValue && it.solarDay.day == today.dayOfMonth
        }.coerceAtLeast(0)
        submitDays()
        // 流时：随所选流日联动，取该流日的 12 时辰
        bindHours()
    }

    /** 流时：所选流日内的 12 时辰，跟随流日联动 */
    private fun bindHours() {
        val day = vm.days.getOrNull(vm.dayIndex)
        if (day == null || !PaipanPrefs.major(host, "scroll_time")) {
            vm.hours = emptyList()
            vm.hourIndex = -1
            binding.timeRow.visibility = View.GONE
            return
        }
        vm.hours = day.getHours()
        // 默认定位到当前时辰（落在该流日时取 index，否则取 0）
        val nowHour = LocalTime.now().hour
        vm.hourIndex = ((nowHour + 1) / 2) % 12
        if (!vm.hours.indices.contains(vm.hourIndex)) vm.hourIndex = 0
        submitHours()
        binding.timeRow.visibility = View.VISIBLE
    }

    private fun submitDays() {
        val stem = vm.baseStem
        val cards = vm.days.map { day ->
            FortuneCard(
                top = "${day.solarDay.month}/${day.solarDay.day}\n日",
                main = day.sixtyCycle.name,
                bottom = host.tenStarShort(stem.getTenStar(day.sixtyCycle.heavenStem).name),
                element = day.sixtyCycle.heavenStem.element.name,
                branchStar = host.branchStarShort(day.sixtyCycle.earthBranch, stem)
            )
        }
        binding.dayList.adapter = dayAdapter
        dayAdapter.submit(cards, vm.dayIndex)
    }

    private fun selectDay(index: Int) {
        vm.dayIndex = index
        submitDays()
        bindHours()   // 流时随流日联动
        onTablesDirty()
        binding.dayList.scrollToPosition(index)
    }

    private fun submitHours() {
        val stem = vm.baseStem
        val cards = vm.hours.map { hour ->
            val cycle = hour.sixtyCycle
            FortuneCard(
                top = "${cycle.earthBranch.name}\n时",
                main = cycle.name,
                bottom = host.tenStarShort(stem.getTenStar(cycle.heavenStem).name),
                element = cycle.heavenStem.element.name,
                branchStar = host.branchStarShort(cycle.earthBranch, stem)
            )
        }
        binding.timeList.adapter = hourAdapter
        hourAdapter.submit(cards, vm.hourIndex)
    }

    private fun selectHour(index: Int) {
        vm.hourIndex = index
        submitHours()
        onTablesDirty()
        binding.timeList.scrollToPosition(index)
    }

    private fun selectMonth(index: Int) {
        vm.monthIndex = index
        binding.dayRow.visibility =
            if (PaipanPrefs.major(host, "scroll_day")) View.VISIBLE else View.GONE
        submitMonths()
        bindDays()
        onTablesDirty()
        binding.monthList.scrollToPosition(index)
    }

    private fun bindMonths(resetSelection: Boolean = false) {
        if (vm.years.getOrNull(vm.yearIndex) == null) return
        if (resetSelection) {
            // 默认只选到流年，流月不选中，流日整排隐藏
            vm.monthIndex = -1
            vm.dayIndex = -1
            vm.days = emptyList()
            vm.hours = emptyList()
            vm.hourIndex = -1
            binding.dayRow.visibility = View.GONE
            binding.timeRow.visibility = View.GONE
        }
        submitMonths()
        bindDays()
    }

    private fun submitMonths() {
        val year = vm.years.getOrNull(vm.yearIndex) ?: return
        val stem = vm.baseStem
        val cards = year.months.mapIndexed { index, month ->
            FortuneCard(
                top = BaziActivity.TERMS.getOrElse(index) { "" } + "\n" +
                    (month.days.firstOrNull()?.let { "${it.solarDay.month}/${it.solarDay.day}" } ?: ""),
                main = month.sixtyCycle.name,
                bottom = host.tenStarShort(stem.getTenStar(month.sixtyCycle.heavenStem).name),
                element = month.sixtyCycle.heavenStem.element.name,
                branchStar = host.branchStarShort(month.sixtyCycle.earthBranch, stem)
            )
        }
        binding.monthList.adapter = monthAdapter
        monthAdapter.submit(cards, vm.monthIndex)
        if (vm.monthIndex >= 0) binding.monthList.scrollToPosition(vm.monthIndex)
    }
}
