package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.afterow.sanyaoyi.databinding.ActivityAppearanceBinding
import com.afterow.sanyaoyi.paipan.PaipanPrefs
import com.afterow.sanyaoyi.paipan.PaipanSettingsActivity
import com.afterow.sanyaoyi.paipan.SealSettingsActivity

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
        binding.sealSummary.text = "${PaipanPrefs.seal1(this)} · ${PaipanPrefs.seal2(this)}"
        val sect = if (PaipanPrefs.sect(this) == PaipanPrefs.SECT_NEXT_DAY) "次日" else "今日"
        binding.paipanSummary.text = "晚子时$sect · 人元司令${PaipanPrefs.renYuan(this).label}"
    }
}
