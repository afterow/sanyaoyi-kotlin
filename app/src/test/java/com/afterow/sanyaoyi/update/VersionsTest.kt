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
    fun `预览版的版本段取前导数字参与排序`() {
        // 1.22.6-rc1 的数字主干是 1.22.6，比 1.22.5 新
        assertTrue(Versions.isNewer("1.22.6-rc1", "1.22.5"))
        assertTrue(Versions.isNewer("1.22.5-beta", "1.22.4"))
        assertTrue(Versions.isNewer("1.23.0-beta", "1.22.4"))
        // 反过来不成立，旧版不会被提示升到更高的预览版以外的旧数字
        assertFalse(Versions.isNewer("1.22.4", "1.22.6-rc1"))
    }

    @Test
    fun `正式版比同号预览版新，预览版不会被当成降级`() {
        // rc 用户会被提示升级到正式版
        assertTrue(Versions.isNewer("1.22.6", "1.22.6-rc1"))
        // 正式版用户不会被 rc 回拉
        assertFalse(Versions.isNewer("1.22.6-rc1", "1.22.6"))
        assertFalse(Versions.isNewer("1.22.6-rc1", "1.22.6-rc2"))
        // 稳定站在 rc 之上时，latest 仍指 1.22.5，不能被 rc 判断成更新
        assertFalse(Versions.isNewer("1.22.5", "1.22.6-rc1"))
    }

    @Test
    fun `带 v 的候选与不带 v 的当前值可互比`() {
        assertTrue(Versions.isNewer("v1.23.0", "1.22.4"))
        assertFalse(Versions.isNewer("1.22.4", "v1.22.4"))
    }
}
