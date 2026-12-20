package com.afterow.sanyaoyi

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.afterow.sanyaoyi.data.AiClient
import com.afterow.sanyaoyi.data.AiConfig
import org.junit.Test
import org.junit.experimental.categories.Category
import com.afterow.sanyaoyi.testing.ScreenshotTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** AI 解读功能页面截图：设置页 + 「我的」页入口 + 解读结果浮窗 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xxhdpi")
@Category(ScreenshotTest::class)
class RenderAiTest {

    private val widthPx = 1233
    private val heightPx = 2742

    private fun shot(view: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        if (view.width == 0 || view.height == 0) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, widthPx, heightPx)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File(System.getProperty("screenshot.dir") ?: "build/screenshots")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("saved ${File(dir, "$name.png").absolutePath}")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-night-xxhdpi")
    fun aiSettingsNight() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        AiConfig.save(context, "sk-demo1234567890abcdef", "https://api.deepseek.com", "deepseek-chat")
        val settings = Robolectric.buildActivity(AiSettingsActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(settings.window.decorView, "ai_settings_night")
    }

    @Test
    fun aiPages() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // 1) AI 设置页（填示例 Key，便于看到掩码与完整表单）
        AiConfig.save(context, "sk-demo1234567890abcdef", "https://api.deepseek.com", "deepseek-chat")
        val settings = Robolectric.buildActivity(AiSettingsActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        shot(settings.window.decorView, "ai_01_settings")

        // 2) 「我的」页：底部新增 AI 解读入口卡片（副标题显示已配置掩码 Key）
        val home = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        home.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)
            .selectedItemId = R.id.nav_profile
        shadowOf(Looper.getMainLooper()).idle()
        shot(home.window.decorView, "ai_02_profile_entry")
    }

    @Test
    fun aiResultSheet() {
        // 确保本测试内有 Key（Robolectric 各测试间 SharedPreferences 可能隔离）
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        AiConfig.save(context, "sk-demo1234567890abcdef", "https://api.deepseek.com", "deepseek-chat")
        // 用注入 transport 返回一段示例解读，展示结果浮窗
        val sample = """
### 卦象总论
本卦天水讼，象征争讼与分歧；变卦水天需，提示以诚信等待时机。大势为先阻后通，不宜强争。

### 动爻解读
二爻动，主争执中宜退让守正，避免激化。

### 建议
所占之事以沟通化解为上，静待对方态度明朗，不必急于求成。

（本解读由 AI 生成，仅供传统文化学习与娱乐参考，不构成现实决策建议。）
        """.trimIndent()
        AiClient.transport = { _, _, _ ->
            org.json.JSONObject().apply {
                put("choices", org.json.JSONArray().apply {
                    put(org.json.JSONObject().apply {
                        put("message", org.json.JSONObject().apply { put("content", sample) })
                    })
                })
            }.toString()
        }
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val sheet = AiResultSheet.open(
            activity,
            "AI 解卦 · 天水讼之水天需",
            com.afterow.sanyaoyi.data.AiPrompts.SYSTEM_GUA,
            "示例"
        )
        shadowOf(Looper.getMainLooper()).idle()
        // 等协程完成（注入 transport 为同步）
        shadowOf(Looper.getMainLooper()).idle()
        val view = sheet.view ?: sheet.requireView()
        shot(view, "ai_03_result_sheet")
        AiClient.transport = null
    }

    @Test
    fun baziNoteAiArea() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        AiConfig.save(context, "sk-demo1234567890abcdef", "https://api.deepseek.com", "deepseek-chat")
        val time = java.time.LocalDateTime.of(2026, 12, 15, 9, 30)
        val activity = Robolectric.buildActivity(
            BaziActivity::class.java, BaziActivity.createIntent(context, time, "男")
        ).setup().get()
        // 切到「断事笔记」tab
        activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs).getTabAt(3)?.select()
        shadowOf(Looper.getMainLooper()).idle()
        // 模拟 AI 解读已生成：显示可编辑区并填入示例文本
        activity.findViewById<android.view.View>(R.id.noteAiPanel).visibility = android.view.View.VISIBLE
        activity.findViewById<android.widget.EditText>(R.id.noteAiInput).setText(
            com.afterow.sanyaoyi.data.AiPrompts.formatAnswer(
                "### 格局总论\n日主甲木生于子月，水旺木相，得令而强。四柱财官印俱备，格局清正。\n\n" +
                "### 喜忌用神\n冬木喜火暖局，以丙火为用，土财为辅。行火运则事业顺遂。\n\n" +
                "（本解读由 AI 生成，仅供传统文化学习与娱乐参考，不构成现实决策建议。）"
            )
        )
        activity.findViewById<android.widget.TextView>(R.id.noteAiStatus).text = "已生成，可修改后点「存入笔记」"
        shadowOf(Looper.getMainLooper()).idle()
        shot(activity.window.decorView, "feat_01_bazi_note_ai")
    }
}
