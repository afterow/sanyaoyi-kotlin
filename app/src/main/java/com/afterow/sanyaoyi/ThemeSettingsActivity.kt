package com.afterow.sanyaoyi

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** 主题配置页：六套主题自由切换，选择后立即重建当前页生效 */
class ThemeSettingsActivity : AppCompatActivity() {

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, ThemeSettingsActivity::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_theme_settings)
        findViewById<View>(R.id.themeBack).setOnClickListener { finish() }
        renderThemes()
    }

    private fun renderThemes() {
        val container = findViewById<LinearLayout>(R.id.themeList)
        container.removeAllViews()
        val current = ThemeManager.current(this)
        AppTheme.entries.forEach { theme ->
            container.addView(buildCard(theme, theme == current))
        }
    }

    private fun buildCard(theme: AppTheme, selected: Boolean): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(AppColors.c(R.color.app_surface), 14f)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        info.addView(TextView(this).apply {
            text = theme.label
            textSize = 16f
            setTextColor(AppColors.c(R.color.app_text))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        info.addView(TextView(this).apply {
            text = theme.subtitle
            textSize = 12f
            setTextColor(AppColors.c(R.color.app_text_2))
            setPadding(0, dp(4), 0, 0)
        })
        head.addView(info)

        head.addView(TextView(this).apply {
            text = if (selected) "✓" else ""
            textSize = 20f
            setTextColor(AppColors.c(R.color.app_accent))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
        })
        card.addView(head)

        val swatches = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        listOf(R.attr.appBg, R.attr.appSurface, R.attr.appAccent, R.attr.appText).forEach { attr ->
            swatches.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(8) }
                background = rounded(ThemeManager.colorOf(this@ThemeSettingsActivity, theme, attr), 8f)
            })
        }
        card.addView(swatches)

        card.setOnClickListener {
            ThemeManager.set(this, theme)
            recreate()
        }
        return card
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun dp(value: Float): Int =
        (value * resources.displayMetrics.density).toInt()
}
