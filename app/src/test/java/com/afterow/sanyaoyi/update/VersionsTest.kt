package com.afterow.sanyaoyi.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版本号比较：更新弹层「要不要提示升级」全靠这一个判定，边界必须钉住。
 */
class VersionsTest {

    @Test
    fun `去掉 v 前缀与空白`() {
        assertEquals("1.22.4", Versions.normalize(" v1.22.4 "))
        assertEquals("1.22.4", Versions.normalize("V1.22.4"))
        assertEquals("1.22.4", Versions.normalize("1.22.4"))
    }

    @Test
    fun `按数字段比较而不是字符串`() {
        assertTrue(Versions.isNewer("1.22.0", "1.21.9"))
        assertFalse(Versions.isNewer("1.21.9", "1.22.0"))
    }

    @Test
    fun `相同版本与更旧版本都不算新`() {
        assertFalse(Versions.isNewer("1.22.4", "1.22.4"))
        assertFalse(Versions.isNewer("1.22.4", "1.23.0"))
        assertFalse(Versions.isNewer("1.9.0", "1.10.0"))
    }

    @Test
    fun `段数不同时缺位按零`() {
        assertFalse(Versions.isNewer("1.22", "1.22.0"))
        assertTrue(Versions.isNewer("1.22.1", "1.22"))
        assertTrue(Versions.isNewer("1.22", "1.21.9"))
    }

    @Test
    fun `非数字段按零不崩`() {
        // "4-beta" 解析失败按 0，所以 1.22.4-beta 不比 1.22.0 新
        assertFalse(Versions.isNewer("1.22.4-beta", "1.22.0"))
        // "5-beta" 同样按 0，不比 1.22.4 新；但前面的大段更高时仍然算新
        assertFalse(Versions.isNewer("1.22.5-beta", "1.22.4"))
        assertTrue(Versions.isNewer("1.23.0-beta", "1.22.4"))
    }

    @Test
    fun `带 v 的候选与不带 v 的当前值可互比`() {
        assertTrue(Versions.isNewer("v1.23.0", "1.22.4"))
        assertFalse(Versions.isNewer("1.22.4", "v1.22.4"))
    }
}
