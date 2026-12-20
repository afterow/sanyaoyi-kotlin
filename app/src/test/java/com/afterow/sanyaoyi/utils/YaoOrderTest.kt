package com.afterow.sanyaoyi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 爻序边界转换单测：锁定「屏幕从上往下」与「数据从下往上」的映射口径。
 * 这是避免「艮被当成震」类 bug 的集中防线。
 */
class YaoOrderTest {

    @Test
    fun `三爻屏幕行号映射为数据索引_上中下对应2_1_0`() {
        assertEquals(2, YaoOrder.screenRowToDataIndex(0, 3))
        assertEquals(1, YaoOrder.screenRowToDataIndex(1, 3))
        assertEquals(0, YaoOrder.screenRowToDataIndex(2, 3))
    }

    @Test
    fun `数据索引映射回屏幕行号_与屏幕到数据互逆`() {
        for (lineCount in 3..6) {
            for (dataIndex in 0 until lineCount) {
                val screenRow = YaoOrder.dataIndexToScreenRow(dataIndex, lineCount)
                assertEquals(dataIndex, YaoOrder.screenRowToDataIndex(screenRow, lineCount))
            }
        }
    }

    @Test
    fun `屏幕从上到下转数据从下往上_艮卦100变001`() {
        // 屏幕从上到下：上爻阳、中爻阴、初爻阴 = [1,0,0]（视觉是「艮」）
        // 数据从下往上：初爻阴、中爻阴、上爻阳 = [0,0,1]（查表得艮）
        assertEquals(listOf(0, 0, 1), YaoOrder.screenToBottomUp(listOf(1, 0, 0)))
    }

    @Test
    fun `列表两向转换互逆`() {
        val bottomUp = listOf(0, 1, 1, 0, 1, 1)
        assertEquals(bottomUp, YaoOrder.screenToBottomUp(YaoOrder.bottomUpToScreen(bottomUp)))
    }
}
