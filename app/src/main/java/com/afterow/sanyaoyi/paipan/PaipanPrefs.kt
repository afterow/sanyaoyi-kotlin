package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.content.SharedPreferences

/**
 * 排盘配置（偏好设置）：选项、默认值与存取。
 *
 * 字段口径对齐「阿轩八字」线上排盘配置，便于对照算法一致：
 *  - sect           晚子时界定（1=次日，2=今日）
 *  - renYuanType    人元司令流派（取用事天干，影响细盘司令）
 *  - blockOrder     整体切换：四柱/流运 谁在前
 *  - natalOrder     四柱切换：年月日时 / 时日月年
 *  - tendOrder      流年大运切换：大运→流年→流月 或反序
 *  - basic/major    基本命盘、专业细盘 的字段显示开关
 *
 * 与 [Appearance] 一致，走 SharedPreferences；默认值集中在 [reset]，
 * 「重置」恢复默认但**不清除真太阳时地区**（该地区在 BaziActivity 里单独存）。
 */
object PaipanPrefs {

    private const val PREFS = "paipan"

    // ---- 存储键 ----
    private const val K_SECT = "sect"
    private const val K_REN_YUAN = "ren_yuan_type"
    private const val K_BLOCK_ORDER = "block_order"
    private const val K_NATAL_ORDER = "natal_order"
    private const val K_TEND_ORDER = "tend_order"
    private const val K_FULL_YEAR_VIEW = "full_year_view"
    private const val K_SAVE_CHART = "save_chart"
    private const val K_BASIC = "basic_"        // 前缀 + 字段名
    private const val K_MAJOR = "major_"        // 前缀 + 字段名
    private const val K_JIUYAO_WHEEL = "jiuyao_wheel" // 九爻盘面：true=圆形洛书盘，false=方框九宫
    private const val K_XCT_WHEEL = "xiaocheng_wheel" // 小成图盘面：true=圆形洛书盘，false=方框九宫
    private const val K_SEAL_1 = "seal_1"       // 水墨分享印章一
    private const val K_SEAL_2 = "seal_2"       // 水墨分享印章二
    private const val K_SIG = "sig_version"     // 配置变更版本号（每次写入自增）
    private const val K_SWITCH_VIBRATE = "switch_vibrate" // 滑动切换排盘页时的震动反馈
    private const val K_HEADER_WEEKDAY = "header_weekday" // 页头日期是否带「星期」

    const val DEFAULT_SEAL_1 = "清和子"
    const val DEFAULT_SEAL_2 = "观命"

    // ---- 取值常量 ----
    const val SECT_NEXT_DAY = 1      // 次日（晚子时日柱算次日）
    const val SECT_SAME_DAY = 2      // 今日（晚子时日柱算当日）

    const val BLOCK_NATAL_FIRST = "natal_first"   // 四柱 | 流运
    const val BLOCK_TEND_FIRST = "tend_first"     // 流运 | 四柱

    const val NATAL_YEAR_FIRST = "year_first"     // 年月日时
    const val NATAL_TIME_FIRST = "time_first"     // 时日月年

    const val TEND_FORWARD = "forward"            // 大运 流年 流月
    const val TEND_REVERSE = "reverse"            // 流月 流年 大运

    // 人元司令六大流派（value -> 显示名/短名/说明）
    val REN_YUAN = listOf(
        RenYuan("ziping", "子平真诠", "子平", "默认流派"),
        RenYuan("yuanhai", "渊海子平", "渊海", "渊海法诀"),
        RenYuan("sanming", "三命通会", "三命", "三命法诀"),
        RenYuan("shenfeng", "神峰通考", "神峰", "神峰法诀"),
        RenYuan("xingping", "星平会海", "星平", "星平法诀"),
        RenYuan("wanyuwu", "万育吾", "万氏", "万氏法诀"),
    )

    // 基本命盘可隐藏字段（key -> 名称）
    val BASIC_FIELDS = listOf(
        "main" to "主星",
        "bottom_hide" to "藏干",
        "assist" to "副星",
        "trend" to "星运",
        "self_seat" to "自坐",
        "pillar_voids" to "空亡",
        "melodic_element" to "纳音",
        "gods" to "神煞",
    )
    // 基本命盘附加图示（默认开）
    val BASIC_EXTRA = listOf(
        "relation_chart" to "智能图示",
        "book_excerpt" to "典籍摘录",
    )

    // 专业细盘字段（key -> 名称）
    val MAJOR_FIELDS = listOf(
        "element_summary" to "日主胎元",
        "main" to "主星",
        "trend" to "星运",
        "self_seat" to "自坐",
        "pillar_voids" to "空亡",
        "melodic_element" to "纳音",
        "gods" to "神煞",
        "scroll_dayun" to "大运",
        "scroll_year" to "流年",
        "scroll_month" to "流月",
        "scroll_day" to "流日",
        "scroll_time" to "流时",
        "prosperity_decline" to "旺相休囚死",
        "tend_relation" to "流运合冲",
        "gods_panel" to "神煞汇总",
    )

    data class RenYuan(val value: String, val label: String, val short: String, val hint: String)

    /**
     * 专业细盘里默认关闭的字段：
     *  - scroll_time     流时：需主动开启 + 选中流日才显示
     *  - element_summary 日主胎元：这行挤占运程空间，默认收起，用户想要再从细盘配置里打开
     */
    val MAJOR_DEFAULT_OFF = setOf("scroll_time", "element_summary")

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------- 读取 ----------------
    fun sect(context: Context): Int = prefs(context).getInt(K_SECT, SECT_NEXT_DAY)

    fun renYuanType(context: Context): String =
        prefs(context).getString(K_REN_YUAN, "ziping") ?: "ziping"

    fun renYuan(context: Context): RenYuan =
        REN_YUAN.firstOrNull { it.value == renYuanType(context) } ?: REN_YUAN.first()

    fun blockOrder(context: Context): String =
        prefs(context).getString(K_BLOCK_ORDER, BLOCK_NATAL_FIRST) ?: BLOCK_NATAL_FIRST

    fun natalOrder(context: Context): String =
        prefs(context).getString(K_NATAL_ORDER, NATAL_YEAR_FIRST) ?: NATAL_YEAR_FIRST

    fun tendOrder(context: Context): String =
        prefs(context).getString(K_TEND_ORDER, TEND_FORWARD) ?: TEND_FORWARD

    fun fullYearView(context: Context): Boolean = prefs(context).getBoolean(K_FULL_YEAR_VIEW, false)

    fun saveChart(context: Context): Boolean = prefs(context).getBoolean(K_SAVE_CHART, true)

    /** 九爻盘面是否用圆形洛书盘（默认方框九宫，与历史版本一致） */
    fun jiuyaoWheel(context: Context): Boolean =
        prefs(context).getBoolean(K_JIUYAO_WHEEL, false)

    fun setJiuyaoWheel(context: Context, wheel: Boolean) = edit(context) { putBoolean(K_JIUYAO_WHEEL, wheel) }

    /** 小成图盘面形态：true 圆形洛书盘，false 方框九宫（默认） */
    fun xiaochengWheel(context: Context): Boolean =
        prefs(context).getBoolean(K_XCT_WHEEL, false)

    fun setXiaochengWheel(context: Context, wheel: Boolean) = edit(context) { putBoolean(K_XCT_WHEEL, wheel) }

    /** 滑动切换排盘页（卦 / 九爻 / 小成图…）时是否震动，默认开 */
    fun switchVibrate(context: Context): Boolean =
        prefs(context).getBoolean(K_SWITCH_VIBRATE, true)

    fun setSwitchVibrate(context: Context, on: Boolean) =
        edit(context) { putBoolean(K_SWITCH_VIBRATE, on) }

    /**
     * 首页与排盘页页头日期是否带「星期」，默认带。
     * 系统字号调大或窄屏时，关掉星期能给右侧四柱腾出位置。
     */
    fun headerWeekday(context: Context): Boolean =
        prefs(context).getBoolean(K_HEADER_WEEKDAY, true)

    fun setHeaderWeekday(context: Context, on: Boolean) =
        edit(context) { putBoolean(K_HEADER_WEEKDAY, on) }

    /**
     * 配置签名：每次写入偏好时自增的版本号，用于判断「设置动过没有」。
     * 只做内存内比较，不落盘、不进备份；任何一次 [edit] 都会得到新值，
     * 不必再全量扫描偏好做字符串拼接。
     */
    fun signature(context: Context): Int = prefs(context).getInt(K_SIG, 0)

    /** 水墨分享印章文字（去掉首尾空白，空串回退默认值） */
    fun seal1(context: Context): String =
        prefs(context).getString(K_SEAL_1, DEFAULT_SEAL_1)?.trim()?.ifBlank { DEFAULT_SEAL_1 } ?: DEFAULT_SEAL_1

    fun seal2(context: Context): String =
        prefs(context).getString(K_SEAL_2, DEFAULT_SEAL_2)?.trim()?.ifBlank { DEFAULT_SEAL_2 } ?: DEFAULT_SEAL_2

    /** 读取某字段是否显示；默认 true */
    fun basic(context: Context, key: String): Boolean =
        prefs(context).getBoolean(K_BASIC + key, true)

    fun major(context: Context, key: String): Boolean =
        prefs(context).getBoolean(K_MAJOR + key, key !in MAJOR_DEFAULT_OFF)

    // ---------------- 写入 ----------------
    fun setSect(context: Context, value: Int) = edit(context) { putInt(K_SECT, value) }

    fun setRenYuanType(context: Context, value: String) = edit(context) { putString(K_REN_YUAN, value) }

    fun setBlockOrder(context: Context, value: String) = edit(context) { putString(K_BLOCK_ORDER, value) }

    fun setNatalOrder(context: Context, value: String) = edit(context) { putString(K_NATAL_ORDER, value) }

    fun setTendOrder(context: Context, value: String) = edit(context) { putString(K_TEND_ORDER, value) }

    fun setFullYearView(context: Context, value: Boolean) = edit(context) { putBoolean(K_FULL_YEAR_VIEW, value) }

    fun setSaveChart(context: Context, value: Boolean) = edit(context) { putBoolean(K_SAVE_CHART, value) }

    fun setSeals(context: Context, s1: String, s2: String) = edit(context) {
        putString(K_SEAL_1, s1.trim())
        putString(K_SEAL_2, s2.trim())
    }

    fun setBasic(context: Context, key: String, value: Boolean) = edit(context) { putBoolean(K_BASIC + key, value) }

    fun setMajor(context: Context, key: String, value: Boolean) = edit(context) { putBoolean(K_MAJOR + key, value) }

    /**
     * 恢复默认偏好。
     * 注意：不清除真太阳时地区（city/longitude，存于 BaziActivity 的 bazi 偏好），
     * 也不动 [Appearance] 的深浅色。
     */
    fun reset(context: Context) = edit(context) {
        clear()
        putInt(K_SECT, SECT_NEXT_DAY)
        putString(K_REN_YUAN, "ziping")
        putString(K_BLOCK_ORDER, BLOCK_NATAL_FIRST)
        putString(K_NATAL_ORDER, NATAL_YEAR_FIRST)
        putString(K_TEND_ORDER, TEND_FORWARD)
        putBoolean(K_FULL_YEAR_VIEW, false)
        putBoolean(K_SAVE_CHART, true)
        putBoolean(K_SWITCH_VIBRATE, true)
        putBoolean(K_HEADER_WEEKDAY, true)
        putString(K_SEAL_1, DEFAULT_SEAL_1)
        putString(K_SEAL_2, DEFAULT_SEAL_2)
        for ((k, _) in BASIC_FIELDS + BASIC_EXTRA) putBoolean(K_BASIC + k, true)
        for ((k, _) in MAJOR_FIELDS) putBoolean(K_MAJOR + k, k !in MAJOR_DEFAULT_OFF)
    }

    /** 统一写入入口：写完顺带把配置签名版本号加一 */
    private inline fun edit(context: Context, block: SharedPreferences.Editor.() -> Unit) {
        val p = prefs(context)
        val next = p.getInt(K_SIG, 0) + 1
        // putInt 放在 block 之后：reset() 里的 clear() 不会把签名一起抹掉
        p.edit().apply(block).putInt(K_SIG, next).apply()
    }
}
