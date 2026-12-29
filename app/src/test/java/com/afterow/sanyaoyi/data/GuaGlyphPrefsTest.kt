package com.afterow.sanyaoyi.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.SanyaoApp
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 卦符显示形态：默认值、循环顺序、越界值回退、文案。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SanyaoApp::class)
class GuaGlyphPrefsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clearPrefs() {
        context.getSharedPreferences("gua_glyph", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `默认文字加卦符`() {
        assertEquals(GuaGlyphPrefs.MODE_TEXT_SYMBOL, GuaGlyphPrefs.mode(context))
        assertEquals("文字 + 卦符", GuaGlyphPrefs.label(GuaGlyphPrefs.mode(context)))
    }

    @Test
    fun `循环顺序 文字加卦符 到 仅卦符 到 文字`() {
        assertEquals(GuaGlyphPrefs.MODE_SYMBOL, GuaGlyphPrefs.next(GuaGlyphPrefs.MODE_TEXT_SYMBOL))
        assertEquals(GuaGlyphPrefs.MODE_TEXT, GuaGlyphPrefs.next(GuaGlyphPrefs.MODE_SYMBOL))
        assertEquals(GuaGlyphPrefs.MODE_TEXT_SYMBOL, GuaGlyphPrefs.next(GuaGlyphPrefs.MODE_TEXT))
    }

    @Test
    fun `写入后读回`() {
        GuaGlyphPrefs.setMode(context, GuaGlyphPrefs.MODE_SYMBOL)
        assertEquals(GuaGlyphPrefs.MODE_SYMBOL, GuaGlyphPrefs.mode(context))
        GuaGlyphPrefs.setMode(context, GuaGlyphPrefs.MODE_TEXT)
        assertEquals(GuaGlyphPrefs.MODE_TEXT, GuaGlyphPrefs.mode(context))
    }

    @Test
    fun `越界值被夹回合法范围`() {
        GuaGlyphPrefs.setMode(context, 99)
        assertEquals(GuaGlyphPrefs.MODE_SYMBOL, GuaGlyphPrefs.mode(context))
        GuaGlyphPrefs.setMode(context, -3)
        assertEquals(GuaGlyphPrefs.MODE_TEXT, GuaGlyphPrefs.mode(context))
    }

    @Test
    fun `存了非法值时读取回退默认`() {
        context.getSharedPreferences("gua_glyph", Context.MODE_PRIVATE)
            .edit().putInt("mode", 42).commit()
        assertEquals(GuaGlyphPrefs.MODE_TEXT_SYMBOL, GuaGlyphPrefs.mode(context))
    }

    @Test
    fun `三种形态文案`() {
        assertEquals("文字", GuaGlyphPrefs.label(GuaGlyphPrefs.MODE_TEXT))
        assertEquals("文字 + 卦符", GuaGlyphPrefs.label(GuaGlyphPrefs.MODE_TEXT_SYMBOL))
        assertEquals("卦符", GuaGlyphPrefs.label(GuaGlyphPrefs.MODE_SYMBOL))
    }

    @Test
    fun `五行上色默认开 可关可开`() {
        assertEquals(true, GuaGlyphPrefs.elementColorEnabled(context))
        GuaGlyphPrefs.setElementColorEnabled(context, false)
        assertEquals(false, GuaGlyphPrefs.elementColorEnabled(context))
        GuaGlyphPrefs.setElementColorEnabled(context, true)
        assertEquals(true, GuaGlyphPrefs.elementColorEnabled(context))
    }
}
