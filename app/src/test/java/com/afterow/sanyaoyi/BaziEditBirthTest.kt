package com.afterow.sanyaoyi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDateTime

/** 命盘页「修改出生时间」入口 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
class BaziEditBirthTest {

    @Test
    fun `点击编辑按钮弹出问真风格时间选择器`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = BaziActivity.createIntent(
            context, LocalDateTime.of(2026, 12, 12, 12, 27), null
        )
        val activity = Robolectric.buildActivity(BaziActivity::class.java, intent).setup().get()
        // 「⋯」菜单里的「编辑出生时间」入口（Robolectric 下直接调入口方法，避免点弹窗列表）
        BaziActivity::class.java.getDeclaredMethod("editBirthTime")
            .apply { isAccessible = true }
            .invoke(activity)
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog is com.afterow.sanyaoyi.widgets.DateTimePickerDialog)
        assertTrue(dialog.isShowing)
    }
}
