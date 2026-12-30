package com.afterow.sanyaoyi.paipan

/**
 * 排盘配置弹层的结构化描述：页签 / 卡片分组 / 选项。
 *
 * 纯数据，不含 UI 逻辑，便于 [PaipanSheetFragment] 按此渲染，也便于后续扩充字段。
 * 分组与文案对齐「阿轩八字」排盘配置。
 */
object SettingsSpec {

    // 三个页签（「显示」页已按需求移除）
    val TABS = listOf("排盘", "基本", "细盘")

    /** 选项 */
    data class Option(val value: String, val label: String, val sub: String)

    /** 卡片分组标题 + 副标题 + 选项（radio），或开关集合 */
    data class Group(
        val title: String,
        val desc: String,
        val tag: String? = null,
        val kind: Kind,
        val options: List<Option> = emptyList(),
        val toggles: List<Pair<String, String>> = emptyList(),   // key -> 名称
    )

    enum class Kind { RADIO, TOGGLE }

    // ================= 页签 1 · 排盘 =================
    val sectOptions = listOf(
        Option(PaipanPrefs.SECT_NEXT_DAY.toString(), "次日", "晚子时日柱算次日"),
        Option(PaipanPrefs.SECT_SAME_DAY.toString(), "今日", "晚子时日柱算当日"),
    )

    val renYuanOptions = PaipanPrefs.REN_YUAN.map {
        Option(it.value, it.short, it.hint)
    }

    // 官方真图：四柱流运格式 = 三行（整体/四柱/流年大运切换），
    // 每行两个选项，label 为逗号分隔的小方块字，选中索引由控制器按偏好值推算。
    val formatRows = listOf(
        Group("整体切换", "", null, Kind.RADIO, listOf(
            Option("0", "四柱,流运", ""), Option("1", "流运,四柱", ""),
        )),
        Group("四柱切换", "", null, Kind.RADIO, listOf(
            Option("0", "时,日,月,年", ""), Option("1", "年,月,日,时", ""),
        )),
        Group("流年大运切换", "", null, Kind.RADIO, listOf(
            Option("0", "大运,流年,流月", ""), Option("1", "流月,流年,大运", ""),
        )),
    )

    val chartTab = listOf(
        Group("晚子时界定", "影响日柱归属", null, Kind.RADIO, sectOptions),
        Group("人元司令", "按流派取用事天干，影响细盘司令", null, Kind.RADIO, renYuanOptions),
        Group("四柱流运格式", "控制列序与阅读方向", null, Kind.RADIO, formatRows.flatMap { it.options }),
        // 三爻（梅花）排盘第二页的盘面形态：与八字无关，但同属「排盘」页的呈现方式，放在本页最末
        Group("九爻盘样式", "三爻排盘「九爻」页：方框九宫或圆形洛书盘", null, Kind.RADIO, listOf(
            Option("box", "方框", "洛书九宫格"),
            Option("wheel", "圆形", "洛书圆图"),
        )),
        Group("小成图盘样式", "三爻排盘「小成图」页：方框九宫或圆形洛书盘", null, Kind.RADIO, listOf(
            Option("box", "方框", "洛书九宫格"),
            Option("wheel", "圆形", "洛书圆图"),
        )),
        Group("交互反馈", "关掉后左右切页不再震动；中宫下滑唤出记录的手势反馈不受影响", null, Kind.TOGGLE,
            toggles = listOf("switch_vibrate" to "切页震动")),
        // 首页四柱卡与排盘页节气卡共用「显示星期」这一条：关掉后日期变短，
        // 系统字号调大或窄屏时右侧四柱就有位置站
        Group("页头日期", "首页与排盘页顶部的时间条：关掉后日期只留年月日", null, Kind.TOGGLE,
            toggles = listOf("header_weekday" to "显示星期")),
    )

    // ================= 页签 2 · 显示 =================
    val displayTab = listOf(
        Group("界面主题", "跟随本地偏好，立即生效", null, Kind.RADIO, listOf(
            Option("light", "浅色", "明亮阅读"),
            Option("dark", "深色", "低光护眼"),
        )),
        Group("排盘偏好", "其他显示开关", null, Kind.TOGGLE, toggles = listOf(
            "full_year_view" to "整年视图",
            "save_chart" to "排盘成功后写入本地档案",
        )),
    )

    // ================= 页签 3 · 基本 =================
    // 「附加图示」组已按需求移除：基本页只保留命盘预览表格（每行开关控制字段）。
    val basicTab = listOf(
        Group("命盘字段", "关闭后仅隐藏基本命盘对应字段", null, Kind.TOGGLE, toggles = PaipanPrefs.BASIC_FIELDS),
    )

    // ================= 页签 4 · 细盘 =================
    val majorTab = listOf(
        Group("细盘字段", "专业细盘各区块显示开关", null, Kind.TOGGLE, toggles = PaipanPrefs.MAJOR_FIELDS),
    )

    fun tabGroups(index: Int): List<Group> = when (index) {
        0 -> chartTab
        1 -> basicTab
        else -> majorTab
    }
}
