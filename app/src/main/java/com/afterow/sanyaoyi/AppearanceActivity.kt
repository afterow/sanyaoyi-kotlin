package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.data.GuaGlyphPrefs
import com.afterow.sanyaoyi.databinding.ActivityAppearanceBinding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.paipan.PaipanSettingsActivity
import com.afterow.sanyaoyi.paipan.SealSettingsActivity
import com.afterow.sanyaoyi.utils.GuaElementColor

/**
 * 外观与排盘：把原来散在「我的」页首的四张卡收成一页。
 *
 * - 外观三件：深浅色开关、主题风格、印章配置；
 * - 排盘一件：晚子时口径与人元司令流派。
 *
 * 这里只做入口与副标题，真正的设置在各自的页里。
 */
class AppearanceActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, AppearanceActivity::class.java)
    }

    private lateinit var binding: ActivityAppearanceBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAppearanceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        binding.backButton.setOnClickListener { finish() }

        binding.darkRow.setOnClickListener {
            val toDark = !Appearance.isDark(this)
            Appearance.setMode(
                applicationContext,
                if (toDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            paint()
        }
        binding.themeRow.setOnClickListener {
            startActivity(ThemeSettingsActivity.createIntent(this))
        }
        binding.sealRow.setOnClickListener {
            startActivity(SealSettingsActivity.createIntent(this))
        }
        binding.glyphRow.setOnClickListener {
            val next = GuaGlyphPrefs.next(GuaGlyphPrefs.mode(this))
            GuaGlyphPrefs.setMode(this, next)
            paint()
            Toast.makeText(this, "卦符：${GuaGlyphPrefs.label(next)}", Toast.LENGTH_SHORT).show()
        }
        binding.glyphColorRow.setOnClickListener {
            val next = !GuaGlyphPrefs.elementColorEnabled(this)
            GuaGlyphPrefs.setElementColorEnabled(this, next)
            paint()
            Toast.makeText(this, if (next) "卦符已按五行上色" else "卦符回到墨色", Toast.LENGTH_SHORT)
                .show()
        }
        binding.paipanRow.setOnClickListener {
            startActivity(PaipanSettingsActivity.createIntent(this))
        }
    }

    override fun onResume() {
        super.onResume()
        paint()
    }

    /** 深色图标 + 三行副标题：从各页回来后立刻是最新值 */
    private fun paint() {
        val dark = Appearance.isDark(this)
        binding.darkToggle.text = if (dark) "☾" else "☀"
        binding.darkSummary.text = if (dark) "夜间 · 点按切换" else "日间 · 点按切换"
        binding.themeSummary.text = ThemeManager.current(this).label
        binding.glyphSummary.text = GuaGlyphPrefs.label(GuaGlyphPrefs.mode(this))
        val colored = GuaGlyphPrefs.elementColorEnabled(this)
        binding.glyphColorState.text = if (colored) "开" else "关"
        binding.glyphColorSummary.text =
            if (colored) "开 · 乾兑金 离火 震巽木 坎水 艮坤土" else "关 · 卦符用墨色"
        // 右侧小徽记跟着偏好走：开启时逐符号按五行着色
        binding.glyphMark.text = if (colored) {
            GuaElementColor.paint(binding.glyphMark.text)
        } else {
            "☰ ☱ ☲ ☳\n☴ ☵ ☶ ☷"
        }
        binding.glyphMark.setTextColor(AppColors.c(R.color.app_text_3))
        binding.sealSummary.text = "${PaipanPrefs.seal1(this)} · ${PaipanPrefs.seal2(this)}"
        val sect = if (PaipanPrefs.sect(this) == PaipanPrefs.SECT_NEXT_DAY) "次日" else "今日"
        binding.paipanSummary.text = "晚子时$sect · 人元司令${PaipanPrefs.renYuan(this).label}"
    }
}
