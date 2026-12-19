package com.afterow.sanyaoyi.pageFrag

import com.afterow.sanyaoyi.R
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 九爻排盘夜间可读性回归。
 *
 * 修复前普通位（非主爻/非可化）用 app_text_2（夜间 #98989D 灰），
 * 在深灰卦盘上对比度不足，阴爻断线「━　━」尤其看不清。
 * 修复后普通位统一用 app_text（日间深、夜间白），主爻/可化保留强调色。
 */
class Page3FragmentTest {

    @Test
    fun `主爻用强调色`() {
        assertEquals(R.color.school_accent, Page3Fragment.colorResFor(master = true, resolved = false))
    }

    @Test
    fun `可化用主题强调色`() {
        assertEquals(R.color.app_accent, Page3Fragment.colorResFor(master = false, resolved = true))
    }

    @Test
    fun `主爻优先于可化`() {
        assertEquals(R.color.school_accent, Page3Fragment.colorResFor(master = true, resolved = true))
    }

    @Test
    fun `普通位用主文字色而非次要灰保证夜间可读`() {
        // 逆卦、阴爻等普通位曾因 app_text_2 夜间偏灰看不清
        assertEquals(R.color.app_text, Page3Fragment.colorResFor(master = false, resolved = false))
    }
}
