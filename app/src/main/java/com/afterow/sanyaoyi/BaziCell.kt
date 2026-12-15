package com.afterow.sanyaoyi

/**
 * 八字表格单元格的视图描述：纯数据，供 BaziTableBuilder 构建表格行使用。
 */
internal data class BaziCell(
    val text: CharSequence,
    val size: Float,
    val color: Int,
    val bold: Boolean = false,
    val sub: String? = null,
    val subColor: Int = 0,
    val singleLine: Boolean = false,
    val alignStart: Boolean = false,
    val verticalTop: Boolean = false,
    /** 换太极点：当前太极点所在的字用金褐色实心胶囊标出（与问真同款） */
    val mark: Boolean = false,
    /** 干支关系聚焦列：淡色底框标出当前连线聚焦的柱 */
    val focus: Boolean = false
)
