package com.afterow.sanyaoyi.utils

/**
 * 爻序边界转换：统一「屏幕展示方向」与「数据约定方向」之间的唯一转换点。
 *
 * 项目内约定（不可随意更改，牵涉存储、引擎、AI 提示词与历史数据）：
 * - 数据方向：从下往上，索引 0 = 初爻（最下），索引 n-1 = 上爻（最上）。
 * - 屏幕方向：从上往下，第 0 行 = 上爻（最上），第 n-1 行 = 初爻（最下）。
 *
 * 二者互为逆序。过去在 Activity / View 里各处手写 reversed() 或硬编码索引，
 * 曾导致「艮被当成震」的 bug。现把所有反转收敛到此对象：
 * - 可点击控件内部用 [screenRowToDataIndex] 把点击行换成数据索引再回调；
 * - 手选页动爻按钮用 [screenRowToDataIndex] 替代硬编码 2/1/0。
 */
object YaoOrder {

    /** 屏幕行号（0 = 最上爻）→ 数据索引（0 = 初爻/最下爻）。 */
    fun screenRowToDataIndex(screenRow: Int, lineCount: Int = 3): Int =
        lineCount - 1 - screenRow

    /** 数据索引（0 = 初爻/最下爻）→ 屏幕行号（0 = 最上爻）。 */
    fun dataIndexToScreenRow(dataIndex: Int, lineCount: Int = 3): Int =
        lineCount - 1 - dataIndex

    /** 屏幕从上到下的爻值列表 → 数据从下往上的爻值列表。 */
    fun screenToBottomUp(screenLines: List<Int>): List<Int> = screenLines.reversed()

    /** 数据从下往上的爻值列表 → 屏幕从上到下的爻值列表。 */
    fun bottomUpToScreen(bottomUpLines: List<Int>): List<Int> = bottomUpLines.reversed()
}
