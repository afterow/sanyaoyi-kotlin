package com.afterow.sanyaoyi

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 语义色 → 主题属性的映射完整性。
 *
 * [ThemeColorMap] 是换肤的单一映射表：代码里 139 处 AppColors.c() 都靠它从
 * 「颜色资源」跳到「主题属性」。少一条映射不会崩溃，只是该颜色在非默认主题下
 * 悄悄退回 @color 默认值，正是「换了主题某块颜色没变」的成因。
 * 因此这里不做「看起来对不对」的像素判断，只钉住结构：映射不重不漏、
 * 六套主题都真的定义了每一个被映射的属性。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeColorMapTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `映射表是颜色资源到主题属性的一一对应`() {
        val attrs = ThemeColorMap.ATTRS.values.toList()
        assertEquals("同一个主题属性不应被两条颜色记录指向", attrs.size, attrs.toSet().size)
        assertEquals("映射条数应与 attrs.xml 中的颜色属性数一致", 77, ThemeColorMap.ATTRS.size)
    }

    @Test
    fun `每条映射的颜色资源都存在`() {
        for ((colorRes, attrRes) in ThemeColorMap.ATTRS) {
            // 资源缺失时 ContextCompat 会抛 NotFoundException，直接暴露坏引用
            ContextCompat.getColor(context, colorRes)
            assertTrue("属性 $attrRes 不应为 0", attrRes != 0)
        }
    }

    @Test
    fun `六套主题都定义了每一个被映射的属性`() {
        for (theme in AppTheme.values()) {
            for ((colorRes, attrRes) in ThemeColorMap.ATTRS) {
                val value = ThemeManager.colorOf(context, theme, attrRes)
                assertTrue(
                    "主题 ${theme.id} 缺少属性 $attrRes（颜色资源 $colorRes）的定义",
                    value != 0
                )
            }
        }
    }

    @Test
    fun `AppColors 取色与主题属性解析一致`() {
        for (theme in AppTheme.values()) {
            ThemeManager.set(context, theme)
            AppColors.init(context)
            for ((colorRes, attrRes) in ThemeColorMap.ATTRS) {
                assertEquals(
                    "主题 ${theme.id} 下 AppColors.c 应等于属性解析值",
                    ThemeManager.colorOf(context, theme, attrRes),
                    AppColors.c(colorRes)
                )
            }
        }
    }
}
