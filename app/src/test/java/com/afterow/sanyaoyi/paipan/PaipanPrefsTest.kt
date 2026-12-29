package com.afterow.sanyaoyi.paipan

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.SanyaoApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 排盘配置：默认值、读写往返、印章空串回退、重置语义、配置签名自增。
 *
 * 这一组是「设置改动是否被排盘採纳」的地基——之前没有纯逻辑用例，只有截图。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class PaipanPrefsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun resetAll() {
        context.getSharedPreferences("paipan", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `默认值`() {
        assertEquals(PaipanPrefs.SECT_NEXT_DAY, PaipanPrefs.sect(context))
        assertEquals("ziping", PaipanPrefs.renYuanType(context))
        assertEquals(PaipanPrefs.BLOCK_NATAL_FIRST, PaipanPrefs.blockOrder(context))
        assertEquals(PaipanPrefs.NATAL_YEAR_FIRST, PaipanPrefs.natalOrder(context))
        assertEquals(PaipanPrefs.TEND_FORWARD, PaipanPrefs.tendOrder(context))
        assertFalse(PaipanPrefs.fullYearView(context))
        assertTrue(PaipanPrefs.saveChart(context))
        assertTrue(PaipanPrefs.switchVibrate(context))
        assertFalse(PaipanPrefs.jiuyaoWheel(context))
        assertFalse(PaipanPrefs.xiaochengWheel(context))
        assertEquals(PaipanPrefs.DEFAULT_SEAL_1, PaipanPrefs.seal1(context))
        assertEquals(PaipanPrefs.DEFAULT_SEAL_2, PaipanPrefs.seal2(context))
    }

    @Test
    fun `写入后读回`() {
        PaipanPrefs.setSect(context, PaipanPrefs.SECT_SAME_DAY)
        PaipanPrefs.setRenYuanType(context, "yuanhai")
        PaipanPrefs.setBlockOrder(context, PaipanPrefs.BLOCK_TEND_FIRST)
        PaipanPrefs.setNatalOrder(context, PaipanPrefs.NATAL_TIME_FIRST)
        PaipanPrefs.setTendOrder(context, PaipanPrefs.TEND_REVERSE)
        PaipanPrefs.setFullYearView(context, true)
        PaipanPrefs.setSwitchVibrate(context, false)

        assertEquals(PaipanPrefs.SECT_SAME_DAY, PaipanPrefs.sect(context))
        assertEquals("yuanhai", PaipanPrefs.renYuanType(context))
        assertEquals("渊海子平", PaipanPrefs.renYuan(context).label)
        assertEquals(PaipanPrefs.BLOCK_TEND_FIRST, PaipanPrefs.blockOrder(context))
        assertEquals(PaipanPrefs.NATAL_TIME_FIRST, PaipanPrefs.natalOrder(context))
        assertEquals(PaipanPrefs.TEND_REVERSE, PaipanPrefs.tendOrder(context))
        assertTrue(PaipanPrefs.fullYearView(context))
        assertFalse(PaipanPrefs.switchVibrate(context))
    }

    @Test
    fun `印章空白回退默认值`() {
        PaipanPrefs.setSeals(context, "  ", "")
        assertEquals(PaipanPrefs.DEFAULT_SEAL_1, PaipanPrefs.seal1(context))
        assertEquals(PaipanPrefs.DEFAULT_SEAL_2, PaipanPrefs.seal2(context))
        PaipanPrefs.setSeals(context, " 无尘 ", "守静")
        assertEquals("无尘", PaipanPrefs.seal1(context))
        assertEquals("守静", PaipanPrefs.seal2(context))
    }

    @Test
    fun `重置回到默认且保留真太阳时地区`() {
        val bazi = context.getSharedPreferences("bazi", Context.MODE_PRIVATE)
        bazi.edit().putString("city", "广州").commit()
        PaipanPrefs.setSect(context, PaipanPrefs.SECT_SAME_DAY)
        PaipanPrefs.setSeals(context, "甲", "乙")

        PaipanPrefs.reset(context)

        assertEquals(PaipanPrefs.SECT_NEXT_DAY, PaipanPrefs.sect(context))
        assertEquals(PaipanPrefs.DEFAULT_SEAL_1, PaipanPrefs.seal1(context))
        // reset 只动 paipan 偏好，不该碰 bazi 里的地区
        assertEquals("广州", bazi.getString("city", ""))
        bazi.edit().clear().commit()
    }

    @Test
    fun `每次写入配置签名自增且重置不清零`() {
        assertEquals(0, PaipanPrefs.signature(context))
        PaipanPrefs.setSect(context, PaipanPrefs.SECT_SAME_DAY)
        val first = PaipanPrefs.signature(context)
        assertTrue(first > 0)
        PaipanPrefs.setSwitchVibrate(context, false)
        assertTrue(PaipanPrefs.signature(context) > first)
        val beforeReset = PaipanPrefs.signature(context)
        PaipanPrefs.reset(context)
        assertTrue("reset 内部的 clear() 不该把签名抹回 0", PaipanPrefs.signature(context) > beforeReset)
    }
}
