package com.afterow.sanyaoyi

import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * 阅读页的「目录」交互：章节列表、上一节/下一节。
 *
 * 从 [BookReaderActivity] 外提。目录只与章节表、当前章节和滚动位置有关，
 * 和排版、主题、顶部栏这些阅读器自身状态无关。
 */

    internal fun BookReaderActivity.showCatalog() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(18f), dp(20f), dp(28f))
        }
        val head = TextView(this).apply {
            text = "目录 · ${chapters.size} 节"
            textSize = 18f
            setTextColor(AppColors.c(R.color.bazi_ink))
            typeface = android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(12f))
        }
        wrap.addView(head)

        if (chapters.isEmpty()) {
            wrap.addView(TextView(this).apply {
                text = "本书正文无明确章节标题，可用「上一节 / 下一节」或点击屏幕上下区域按页阅读。"
                textSize = 14f
                setTextColor(AppColors.c(R.color.bazi_ink2))
                setPadding(0, dp(20f), 0, dp(20f))
            })
        }

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        chapters.forEachIndexed { idx, ch ->
            val tv = TextView(this).apply {
                text = ch.title
                textSize = 15f
                setPadding(dp(10f), dp(11f), dp(10f), dp(11f))
                if (idx == currentChapter) {
                    setTextColor(AppColors.c(R.color.school_accent))
                    typeface = android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD)
                    setBackgroundColor(AppColors.c(R.color.school_accent_soft))
                } else {
                    setTextColor(AppColors.c(R.color.bazi_ink2))
                }
                setOnClickListener {
                    currentChapter = idx
                    scrollToOffset(ch.offset)
                    sheet.dismiss()
                }
            }
            list.addView(tv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val scrollSheet = ScrollView(this).apply { addView(list) }
        wrap.addView(scrollSheet, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        sheet.setContentView(wrap)
        sheet.show()
    }

    /** 上一节 / 下一节；无目录时按一屏翻页 */
    internal fun BookReaderActivity.stepChapter(delta: Int) {
        if (chapters.isNotEmpty()) {
            val next = (currentChapter + delta).coerceIn(0, chapters.lastIndex)
            if (next == currentChapter) {
                Toast.makeText(this, if (delta > 0) "已是最后一节" else "已是第一节", Toast.LENGTH_SHORT).show()
                return
            }
            currentChapter = next
            scrollToOffset(chapters[next].offset)
        } else {
            stepPage(delta)
        }
    }
