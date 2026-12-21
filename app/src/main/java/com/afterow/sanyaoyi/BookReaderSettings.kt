package com.afterow.sanyaoyi

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * 阅读页的「排版设置」面板：字号、行距、底色的三选一按钮组。
 *
 * 从 [BookReaderActivity] 外提。面板只改排版状态并落库，不参与正文渲染，
 * 单独成文件后阅读页主体能专注在滚动与进度上。
 */

    internal fun BookReaderActivity.showSettings() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(28f))
        }
        wrap.addView(TextView(this).apply {
            text = "阅读设置"
            textSize = 18f
            setTextColor(AppColors.c(R.color.bazi_ink))
            typeface = android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(14f))
        })

        wrap.addView(row("字号", arrayOf("A-", "A+"), arrayOf(
            { adjustSize(-1f) }, { adjustSize(1f) }
        )))
        wrap.addView(row("行距", arrayOf("紧凑", "标准", "宽松"), arrayOf(
            { setSpacing(4f) }, { setSpacing(8f) }, { setSpacing(14f) }
        )))
        wrap.addView(row("主题", arrayOf("纸白", "护眼", "夜读"), arrayOf(
            { pickTheme(0) }, { pickTheme(1) }, { pickTheme(2) }
        )))
        sheet.setContentView(wrap)
        sheet.show()
    }

    internal fun BookReaderActivity.row(label: String, btnTexts: Array<String>, actions: Array<() -> Unit>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, dp(8f))
        }
        row.addView(TextView(this).apply {
            text = label
            textSize = 15f
            setTextColor(AppColors.c(R.color.bazi_ink2))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnTexts.forEachIndexed { i, t ->
            box.addView(TextView(this).apply {
                text = t
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
                setTextColor(AppColors.c(R.color.bazi_ink))
                background = resources.getDrawable(R.drawable.bg_book_btn_ghost, null)
                setOnClickListener { actions.getOrNull(i)?.invoke() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6f) })
        }
        row.addView(box, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2.2f))
        return row
    }

    internal fun BookReaderActivity.adjustSize(delta: Float) {
        val next = (textSizeSp + delta).coerceIn(13f, 32f)
        if (next == textSizeSp) {
            Toast.makeText(this, if (delta > 0) "已是最大字号" else "已是最小字号", Toast.LENGTH_SHORT).show()
            return
        }
        textSizeSp = next
        prefs.edit {
            putFloat("size", textSizeSp)
        }
        applyTypeface()
    }

    internal fun BookReaderActivity.setSpacing(v: Float) {
        lineSpacingDp = v
        prefs.edit().putFloat("spacing", v).apply()
        applyTypeface()
    }

    internal fun BookReaderActivity.pickTheme(index: Int) {
        themeIndex = index
        prefs.edit().putInt("theme", index).apply()
        applyTheme()
    }
