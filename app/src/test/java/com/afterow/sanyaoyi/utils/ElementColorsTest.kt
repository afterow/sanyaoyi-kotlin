package com.afterow.sanyaoyi.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.AppColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 五行配色：木火土金水在日间/夜间各自取到不同的颜色。
 *
 * 这类「when 分支复制粘贴」的映射一旦写错（例如土和金用了同一个色值），
 * 排盘看起来仍然正常，只是五行辨识度丢失，截图对比也难发现，用纯色值断言更直接。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ElementColorsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val elements = listOf("木", "火", "土", "金", "水")

    @Before
    fun initColors() {
        AppColors.init(context)
    }

    @Test
    fun `五种元素在日间取到五个不同颜色`() {
        val colors = elements.map { ElementColors.of(it, dark = false) }
        assertEquals("五行配色不应重复", colors.size, colors.toSet().size)
        assertTrue("颜色不应为 0", colors.none { it == 0 })
    }

    @Test
    fun `五种元素在夜间取到五个不同颜色`() {
        val colors = elements.map { ElementColors.of(it, dark = true) }
        assertEquals("夜间五行配色不应重复", colors.size, colors.toSet().size)
        assertTrue("颜色不应为 0", colors.none { it == 0 })
    }

    @Test
    fun `未知元素回退到水的配色`() {
        // 三爻/八字里出现空串、别名时不能让界面无颜色
        assertEquals(ElementColors.of("水"), ElementColors.of("", dark = false))
        assertEquals(ElementColors.of("水", dark = true), ElementColors.of("未知", dark = true))
    }
}
