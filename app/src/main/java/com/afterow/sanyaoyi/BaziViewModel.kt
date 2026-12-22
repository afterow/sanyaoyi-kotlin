package com.afterow.sanyaoyi

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.afterow.sanyaoyi.utils.SolarCorrection
import com.tyme.eightchar.ChildLimit
import com.tyme.eightchar.DecadeFortune
import com.tyme.eightchar.EightChar
import com.tyme.enums.Gender
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle
import com.tyme.sixtycycle.SixtyCycleDay
import com.tyme.sixtycycle.SixtyCycleYear
import com.tyme.solar.SolarTerm
import com.tyme.solar.SolarTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * 八字排盘的状态与领域逻辑。
 *
 * 从 BaziActivity 上移的全部业务状态与纯计算：命盘推导、大运/流年/流月/流日、
 * 太极点、胎命身、文本生成。Activity 只保留生命周期、View 绑定与事件分发。
 */
class BaziViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        /**
         * 仅供单元测试注入：设为 Main.immediate 可让后台计算同步完成，
         * 避免 Robolectric 的 Looper.idle() 等不到后台线程导致渲染竞态。生产环境保持 null。
         */
        @Volatile
        var testComputeDispatcher: CoroutineDispatcher? = null

        const val PREF = "bazi"
        const val KEY_GENDER = "gender"
        const val KEY_CITY = "city"
        const val KEY_LONGITUDE = "longitude"

        val TERMS = listOf(
            "立春", "惊蛰", "清明", "立夏", "芒种", "小暑",
            "立秋", "白露", "寒露", "立冬", "大雪", "小寒"
        )

        /** 月支顺序：0=子 … 11=亥，与 TERMS（寅起）错位，故 commander 中按此下标取节 */
        val BRANCHES = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    }

    // ---------------- 输入状态 ----------------
    var instantMode: Boolean = false
    lateinit var birthTime: LocalDateTime
    var gender: Gender = Gender.MAN
    var locationName: String = "不校正（北京时间）"
    var longitude: Double? = null

    // ---------------- 派生状态（由 recompute 计算） ----------------
    lateinit var chartTime: LocalDateTime
    lateinit var solarTime: SolarTime
    lateinit var eightChar: EightChar

    var tabIndex: Int = 1
    var shenShaColumns: List<List<String>> = emptyList()
    var decades: List<DecadeFortune> = emptyList()
    var years: List<SixtyCycleYear> = emptyList()
    var minors: List<SixtyCycle> = emptyList()
    var days: List<SixtyCycleDay> = emptyList()
    var hours: List<com.tyme.sixtycycle.SixtyCycleHour> = emptyList()  // 所选流日的 12 时辰（流时）
    var decadeIndex: Int = 0
    var yearIndex: Int = 0
    var monthIndex: Int = -1
    var minorIndex: Int = 0
    var dayIndex: Int = -1
    var hourIndex: Int = -1
    /** 大运行合并列表（小运在前 + 大运在后）中的高亮下标，-1 表示未定 */
    var decadeListSelection: Int = -1

    /** 太极点：为空即本命日主 */
    var taijiStem: HeavenStem? = null
    var taijiPicking: Boolean = false
    var fetalBodyMode: Boolean = false
    var detailShenShaExpanded: Boolean = false
    var detailShenShaData: List<List<String>> = emptyList()
    /** 细盘干支关系聚焦列；-1 表示默认聚焦日主。点击某柱后切换为该列 */
    var relationFocusCol: Int = -1
    /** 独立干支关系图可见的关系类型；默认全部显示 */
    var relationFilter: Set<String> = setOf("合", "冲", "刑", "害", "克", "生")

    val baseStem: HeavenStem
        get() = taijiStem ?: eightChar.day.heavenStem

    val isDayMaster: Boolean get() = taijiStem == null

    // ---------------- 领域计算 ----------------

    /**
     * 计算所跑的调度器。默认后台线程，避免排盘/大运生成阻塞主线程。
     * 测试环境可注入 Main.immediate 以保持同步、让截图断言稳定。
     */
    var computeDispatcher: CoroutineDispatcher = testComputeDispatcher ?: Dispatchers.Default

    /**
     * 一次性完成全部重计算：真太阳时/四柱 + 大运/流年列表。
     * 纯数据计算，不触碰任何 UI，可在后台线程安全执行；结束后回调用方线程渲染。
     */
    suspend fun computeAll() = withContext(computeDispatcher) {
        recompute()
        buildFortunes()
        minors = buildMinors()
        minorIndex = minorIndexForToday()
    }

    /** 由出生时间与经度校正，重算真太阳时、干支历与四柱 */
    fun recompute() {
        chartTime = longitude?.let { SolarCorrection.apparentTime(birthTime, it) } ?: birthTime
        solarTime = SolarTime.fromYmdHms(
            chartTime.year, chartTime.monthValue, chartTime.dayOfMonth,
            chartTime.hour, chartTime.minute, chartTime.second
        )
        eightChar = solarTime.lunarHour.eightChar
    }

    /** 周岁：生日是否已过 */
    fun actualAge(): Int {
        val now = LocalDate.now()
        var age = now.year - solarTime.solarDay.year
        if (now.monthValue < solarTime.solarDay.month ||
            (now.monthValue == solarTime.solarDay.month && now.dayOfMonth < solarTime.solarDay.day)
        ) {
            age--
        }
        return age
    }

    /** 虚岁 + 周岁 */
    fun ageText(): String {
        val today = LocalDate.now()
        val virtual = today.year - birthTime.year + 1
        var actual = today.year - birthTime.year
        if (today.monthValue < birthTime.monthValue ||
            (today.monthValue == birthTime.monthValue && today.dayOfMonth < birthTime.dayOfMonth)
        ) {
            actual -= 1
        }
        return "虚岁 $virtual　周岁 ${actual.coerceAtLeast(0)}"
    }

    /** 出生当日所处的节气名（水墨分享图背景用） */
    fun birthTermName(): String {
        val birthDate = LocalDate.of(birthTime.year, birthTime.monthValue, birthTime.dayOfMonth)
        return (-1..1).flatMap { offset ->
            (0 until 24).map { SolarTerm.fromIndex(birthTime.year + offset, it) }
        }.filter {
            val d = LocalDate.of(it.solarDay.year, it.solarDay.month, it.solarDay.day)
            !d.isAfter(birthDate)
        }.maxByOrNull {
            LocalDate.of(it.solarDay.year, it.solarDay.month, it.solarDay.day)
        }?.name ?: "立春"
    }

    /** 出生所处节气与下一个节气 */
    fun buildTermText(): String {
        val birthDate = LocalDate.of(birthTime.year, birthTime.monthValue, birthTime.dayOfMonth)
        val terms = (-1..1).flatMap { offset ->
            (0 until 24).map { SolarTerm.fromIndex(birthTime.year + offset, it) }
        }
        fun dateOf(term: SolarTerm) = LocalDate.of(
            term.solarDay.year, term.solarDay.month, term.solarDay.day
        )
        val past = terms.filter { !dateOf(it).isAfter(birthDate) }.maxByOrNull { dateOf(it) }
            ?: return ""
        val future = terms.filter { dateOf(it).isAfter(birthDate) }.minByOrNull { dateOf(it) }
            ?: return ""
        val passed = ChronoUnit.DAYS.between(dateOf(past), birthDate)
        return "${past.name} ${dateOf(past).monthValue}-${dateOf(past).dayOfMonth}（第 ${passed + 1} 天）" +
            " → ${future.name} ${dateOf(future).monthValue}-${dateOf(future).dayOfMonth}"
    }

    /** 十神分组统计：比劫 / 食伤 / 财 / 官杀 / 印 */
    fun tenStarSummary(): String {
        val dayStem = baseStem
        val counts = linkedMapOf(
            "比劫" to 0, "食伤" to 0, "财" to 0, "官杀" to 0, "印" to 0
        )
        fun add(name: String) {
            val group = when (name) {
                "比肩", "劫财" -> "比劫"
                "食神", "伤官" -> "食伤"
                "正财", "偏财" -> "财"
                "正官", "七杀" -> "官杀"
                "正印", "偏印" -> "印"
                else -> null
            } ?: return
            counts[group] = (counts[group] ?: 0) + 1
        }
        listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour)
            .forEachIndexed { index, pillar ->
                if (index != 2) add(dayStem.getTenStar(pillar.heavenStem).name)
                pillar.earthBranch.hideHeavenStems.forEach {
                    add(dayStem.getTenStar(it.heavenStem).name)
                }
            }
        return counts.entries.joinToString(" · ") { "${it.key} ${it.value}" }
    }

    /** 元男/元女所在列 */
    fun masterColumnIndex(columns: List<SixtyCycle>, dayPos: Int): Int {
        val stem = baseStem.name
        if (columns.getOrNull(dayPos)?.heavenStem?.name == stem) return dayPos
        val found = columns.indexOfFirst { it.heavenStem.name == stem }
        return if (found >= 0) found else dayPos
    }

    fun decadeIndexOfYear(year: Int): Int = decades.indexOfFirst {
        year in it.startSixtyCycleYear.year..it.endSixtyCycleYear.year
    }

    /** 起运信息 */
    data class FortuneMeta(
        val childLimit: ChildLimit,
        val direction: String,
        val startTime: LocalDateTime,
        val commander: HeavenStem?
    )

    fun fortuneMeta(): FortuneMeta {
        val childLimit = ChildLimit.fromSolarTime(solarTime, gender)
        val direction = if (childLimit.isForward) "顺行" else "逆行"
        val startTime = birthTime
            .plusYears(childLimit.yearCount.toLong())
            .plusMonths(childLimit.monthCount.toLong())
            .plusDays(childLimit.dayCount.toLong())

        // 人元司令：按配置流派 + 出生日距当月「节」的天数分日用事取司令天干
        val school = com.afterow.sanyaoyi.paipan.PaipanPrefs.renYuanType(getApplication())
        val commander = commanderByConfig(school)
        return FortuneMeta(childLimit, direction, startTime, commander)
    }

    /**
     * 依配置流派计算司令天干：
     * 月支下标 + 出生日距该月「节」的天数 → RenYuanCommander 分日用事表。
     */
    private fun commanderByConfig(school: String): HeavenStem? {
        val monthBranch = eightChar.month.earthBranch.name
        val branchIndex = BRANCHES.indexOf(monthBranch)
        if (branchIndex < 0) return null
        // 该月对应的「节」：TERMS 从寅(立春)起，而 branchIndex 从子起，故 +10 取模
        val jieName = TERMS[(branchIndex + 10) % 12]
        val birthDay = solarTime.solarDay
        // 取不晚于出生日、且最近的那个「节」（跨年时试前后一年）；tyme SolarDay.subtract 直接给天数差
        val jieDay = listOf(birthDay.year - 1, birthDay.year, birthDay.year + 1)
            .mapNotNull { year ->
                runCatching { SolarTerm.fromName(year, jieName).solarDay }.getOrNull()
            }
            .filter { !it.isAfter(birthDay) }
            .minByOrNull { birthDay.subtract(it) }  // 差越小越近
            ?: birthDay
        val daysSinceJie = birthDay.subtract(jieDay)
        return com.afterow.sanyaoyi.utils.RenYuanCommander.commander(branchIndex, daysSinceJie, school)
    }

    /** 五行个数统计（木火土金水 -> 数量） */
    fun elementCounts(): Map<String, Int> {
        val elements = mutableListOf<String>()
        listOf(eightChar.year, eightChar.month, eightChar.day, eightChar.hour).forEach {
            elements += it.heavenStem.element.name
            elements += it.earthBranch.element.name
        }
        return linkedMapOf("木" to 0, "火" to 0, "土" to 0, "金" to 0, "水" to 0).apply {
            elements.forEach { this[it] = (this[it] ?: 0) + 1 }
        }
    }

    /** 日主与五行个数摘要（细盘不再展示，AI 解读与分享长图仍要用） */
    fun elementSummary(): String {
        val dayStem = eightChar.day.heavenStem
        val counts = elementCounts().entries.joinToString("　") { (element, count) ->
            if (count == 0) "$element 缺" else "$element $count"
        }
        return "日主 ${dayStem.name}${dayStem.element.name}　$counts"
    }

    /** 生成十步大运与百年流年，并定位到今年 */
    fun buildFortunes() {
        val childLimit = ChildLimit.fromSolarTime(solarTime, gender)
        val list = mutableListOf<DecadeFortune>()
        var decade: DecadeFortune = childLimit.startDecadeFortune
        repeat(10) {
            list += decade
            decade = decade.next(1)
        }
        decades = list

        years = buildList {
            val firstDecadeYear = list.first().startSixtyCycleYear
            var cursor = firstDecadeYear
            repeat(126) { cursor = cursor.next(-1) }
            while (cursor.year < firstDecadeYear.year) {
                add(cursor)
                cursor = cursor.next(1)
            }
            list.forEach { item ->
                var itemCursor = item.startSixtyCycleYear
                repeat(10) {
                    add(itemCursor)
                    itemCursor = itemCursor.next(1)
                }
            }
        }

        val currentYear = LocalDate.now().year
        decadeIndex = decadeIndexOfYear(currentYear).coerceAtLeast(0)
        yearIndex = years.indexOfFirst { it.year == currentYear }.takeIf { it >= 0 } ?: 0
    }

    /** 小运列表（起运前逐年一柱） */
    fun buildMinors(): List<SixtyCycle> {
        val startAge = decades.firstOrNull()?.startAge ?: 1
        val yearYang = eightChar.year.heavenStem.name in listOf("甲", "丙", "戊", "庚", "壬")
        val forward = (gender == Gender.MAN) == yearYang
        val step = if (forward) 1 else -1
        val count = (startAge - 1).coerceAtLeast(0)
        return (0 until count).map { index -> eightChar.hour.next(step * index) }
    }

    /** 当前是否已起运：今年 >= 起运年 */
    fun hasStartedFortune(): Boolean {
        val startYear = decades.firstOrNull()?.startSixtyCycleYear?.year ?: return false
        return LocalDate.now().year >= startYear
    }

    /** 小运默认选中位置 */
    fun minorIndexForToday(): Int {
        val currentYear = LocalDate.now().year
        val startYear = decades.firstOrNull()?.startSixtyCycleYear?.year ?: currentYear
        return when {
            minors.isEmpty() -> -1
            currentYear < startYear -> (currentYear - birthTime.year).coerceIn(1, minors.size) - 1
            else -> 0
        }
    }

    /** 笔记时间标签：当前选中的流年、流月、流日 */
    fun noteLabel(): String {
        val year = years.getOrNull(yearIndex)
        val month = year?.months?.getOrNull(monthIndex)
        val day = days.getOrNull(dayIndex)
        if (year == null || month == null) return ""
        val builder = StringBuilder("${year.year}年 ${TERMS.getOrElse(monthIndex) { "" }}")
        builder.append(" ${month.sixtyCycle.name}月")
        if (day != null) builder.append(" ${day.sixtyCycle.name}日")
        return builder.toString()
    }

    /** 流年与四柱、大运的冲克命中 */
    fun fortuneHintHits(): List<String> {
        val year = years.getOrNull(yearIndex) ?: return emptyList()
        val flow = year.sixtyCycle
        val clashPairs = setOf(
            "子午", "丑未", "寅申", "卯酉", "辰戌", "巳亥",
            "午子", "未丑", "申寅", "酉卯", "戌辰", "亥巳"
        )
        val keMap = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")
        val targets = listOf(
            "年柱" to eightChar.year, "月柱" to eightChar.month,
            "日柱" to eightChar.day, "时柱" to eightChar.hour
        ) + listOfNotNull(decades.getOrNull(decadeIndex)?.let { "大运" to it.sixtyCycle })
        val hits = mutableListOf<String>()
        targets.forEach { (label, pillar) ->
            val stemA = flow.heavenStem.element.name
            val stemB = pillar.heavenStem.element.name
            val ke = keMap[stemA] == stemB || keMap[stemB] == stemA
            val clash = (flow.earthBranch.name + pillar.earthBranch.name) in clashPairs
            val sameStem = flow.heavenStem.name == pillar.heavenStem.name
            val sameBranch = flow.earthBranch.name == pillar.earthBranch.name
            val text = when {
                ke && clash -> "天克地冲"
                clash -> "地冲"
                ke -> "天克"
                sameStem && sameBranch -> "伏吟"
                sameBranch -> "地伏吟"
                sameStem -> "天比"
                else -> ""
            }
            if (text.isNotEmpty()) hits += label + text
        }
        return hits
    }
}
