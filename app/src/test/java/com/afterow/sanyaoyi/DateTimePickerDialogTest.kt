package com.afterow.sanyaoyi

import android.content.Context
import android.os.Looper
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.widgets.DateTimePickerDialog
import com.afterow.sanyaoyi.widgets.WheelView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** 问真风格时间选择器：三模式渲染、四柱预览、确定回调 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class DateTimePickerDialogTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Context>()

    private fun findTexts(v: android.view.View, out: MutableList<String>) {
        if (v is TextView && !v.text.isNullOrEmpty()) out.add(v.text.toString())
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findTexts(v.getChildAt(i), out)
    }

    private fun findText(v: android.view.View, label: String): TextView? {
        if (v is TextView && v.text?.toString() == label) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) findText(v.getChildAt(i), label)?.let { return it }
        }
        return null
    }

    private fun countWheels(v: android.view.View): Int {
        var n = if (v is WheelView) 1 else 0
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) n += countWheels(v.getChildAt(i))
        return n
    }

    @Test
    fun `默认公历模式显示四柱与五列滚轮`() {
        val d = DateTimePickerDialog(ctx(), LocalDateTime.of(2026, 12, 14, 5, 4)) { _ -> }
        d.show()
        shadowOf(Looper.getMainLooper()).idle()
        val root = d.window!!.decorView
        val texts = mutableListOf<String>(); findTexts(root, texts)
        // 四柱分配到各列标题：年丙午/月庚子/日壬戌/时癸卯
        assertTrue("年列应有丙午: $texts", texts.contains("丙午"))
        assertTrue("月列应有庚子: $texts", texts.contains("庚子"))
        assertTrue("日列应有壬戌: $texts", texts.contains("壬戌"))
        assertTrue("时列应有癸卯: $texts", texts.contains("癸卯"))
        assertEquals("公历应有5列滚轮", 5, countWheels(root))
        assertTrue(texts.contains("公历") && texts.contains("农历") && texts.contains("四柱"))
        d.dismiss()
    }

    @Test
    fun `确定按钮回调选中时间`() {
        var confirmed: LocalDateTime? = null
        val initial = LocalDateTime.of(2026, 12, 14, 5, 4)
        val d = DateTimePickerDialog(ctx(), initial) { confirmed = it }
        d.show()
        shadowOf(Looper.getMainLooper()).idle()
        // 找到「确定」并点击
        fun clickOk(v: android.view.View) {
            if (v is TextView && v.text == "确定") v.performClick()
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) clickOk(v.getChildAt(i))
        }
        clickOk(d.window!!.decorView)
        assertEquals(initial, confirmed)
    }

    @Test
    fun `公历支持边界年份 1 到 9998 不崩`() {
        for (y in listOf(1, 2026, 9998)) {
            val d = DateTimePickerDialog(ctx(), LocalDateTime.of(y, 6, 15, 12, 30)) { _ -> }
            d.show()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("年份 $y 应有5列滚轮", 5, countWheels(d.window!!.decorView))
            d.dismiss()
        }
    }

    @Test
    fun `边界年份农历与四柱模式不崩`() {
        for (y in listOf(1, 9998)) {
            val d = DateTimePickerDialog(ctx(), LocalDateTime.of(y, 6, 15, 12, 30)) { _ -> }
            d.show()
            shadowOf(Looper.getMainLooper()).idle()
            fun clickTab(label: String, v: android.view.View) {
                if (v is TextView && v.text == label) v.performClick()
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) clickTab(label, v.getChildAt(i))
            }
            clickTab("农历", d.window!!.decorView)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("农历 $y 仍应有滚轮", countWheels(d.window!!.decorView) >= 4)
            clickTab("四柱", d.window!!.decorView)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("四柱 $y 应有4列滚轮", 4, countWheels(d.window!!.decorView))
            d.dismiss()
        }
    }

    /**
     * 窄屏（vivo X300 一类 844×1920 上报过问题）下三段式分段 + 今 + 确定会顶出一行，
     * 确定被挤到屏幕外。分段改成横向滚动并吃掉剩余宽度后，确定必须完整落在窗口内。
     */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun `窄屏顶栏不把确定挤出屏幕`() {
        val d = DateTimePickerDialog(ctx(), LocalDateTime.of(2026, 12, 14, 5, 4)) { _ -> }
        d.show()
        shadowOf(Looper.getMainLooper()).idle()
        val root = d.window!!.decorView
        val dm = ctx().resources.displayMetrics
        val wpx = (320 * dm.density).toInt()
        root.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(wpx, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)

        val ok = findText(root, "确定")
        assertTrue("应有确定按钮", ok != null)
        assertTrue("确定按钮宽度应正常：${ok!!.width}", ok.width > 0)
        assertTrue(
            "确定右边界 ${ok.right} 应在窗口宽 ${root.width} 之内",
            ok.right <= root.width
        )
        val now = findText(root, "今")
        assertTrue("今按钮也应在窗口内：${now?.right}", now != null && now.right <= root.width)
    }
}
