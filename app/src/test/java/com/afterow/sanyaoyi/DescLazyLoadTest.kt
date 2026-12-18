package com.afterow.sanyaoyi

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.utils.ShenSha
import com.afterow.sanyaoyi.utils.ShiShen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 回归测试：神煞 / 十神释义的按需加载路径（ensureLoaded 双重检查锁）。
 *
 * 释义由「启动时解析 assets」改为「首次 desc() 按需加载」后，原有神煞测试
 * （ShenShaCheckTest / ShenShaBulkTest）只覆盖 calculate() 计算逻辑，
 * desc()/describe() 这条加载路径零覆盖。此处验证释义能被正确加载、字面换行被还原，
 * 以及缺项查询安全返回空，防止懒加载失效导致释义全空或转义串直接暴露给用户。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DescLazyLoadTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `十神释义可加载且字面换行被还原`() {
        ShiShen.init(app())
        val d = ShiShen.desc("比肩")
        assertNotNull("比肩释义应能从 assets 加载", d)
        assertTrue("tip 不应为空", d!!.tip.isNotBlank())
        assertTrue("字面反斜杠n应被还原为真实换行", d.tip.contains('\n'))
        assertFalse("不应残留字面转义序列", d.tip.contains("\\n"))
    }

    @Test
    fun `神煞释义可加载出精评与古决`() {
        ShenSha.init(app())
        val d = ShenSha.desc("太极贵人")
        assertNotNull("太极贵人释义应能从 assets 加载", d)
        assertTrue("comment 不应为空", d!!.comment.isNotBlank())
        assertTrue("classic 不应为空", d.classic.isNotBlank())
    }

    @Test
    fun `查询不存在的Key安全返回空`() {
        ShiShen.init(app())
        assertNull("不存在的十神应返回 null 而非抛错", ShiShen.desc("不存在的十神__test"))
    }
}
