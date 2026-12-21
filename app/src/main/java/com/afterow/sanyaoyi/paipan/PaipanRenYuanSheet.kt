package com.afterow.sanyaoyi.paipan

import android.graphics.Typeface
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.utils.RenYuanCommander

/**
 * 人元司令分日说明弹层：按流派列出二十四节气内的司令分日表。
 *
 * 从 [PaipanSettingsSection] 拆出。这块只是一个说明弹窗，与设置项的状态读写无关。
 */

    /** 人元司令流派排法弹窗：点击任一流派后展示其分日用事表与考据说明 */
internal fun PaipanSheetController.showRenYuanSheet(school: String) {
        val doc = RenYuanCommander.doc(school)
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppColors.c(R.color.cfg_paper))
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }

        body.addView(TextView(context).apply {
            text = "${doc.title} · 人元司令分日"
            textSize = 18f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        body.addView(TextView(context).apply {
            text = doc.source
            textSize = 12f
            setTextColor(AppColors.c(R.color.cfg_green))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        })
        // 典籍原文：逐字核对的古文 + 出处
        body.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            addView(TextView(context).apply {
                text = "典籍原文"
                textSize = 11.5f
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.cfg_green))
            })
            addView(TextView(context).apply {
                text = doc.classic
                textSize = 13f
                setTextColor(AppColors.c(R.color.cfg_ink))
                setPadding(dp(0), dp(5), dp(0), dp(2))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(TextView(context).apply {
                text = "—— ${doc.classicSource}"
                textSize = 11f
                setTextColor(AppColors.c(R.color.cfg_ink_3))
            })
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(9) })

        // 起例说明：淡绿底卡片，与配置页选中态同款
        body.addView(TextView(context).apply {
            text = doc.rule
            textSize = 12.5f
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            setBackgroundResource(R.drawable.bg_opt_selected)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(9) }
        })
        body.addView(TextView(context).apply {
            text = "十二个月分日用事（节后起算）"
            textSize = 13f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(13) }
        })
        RenYuanCommander.monthLines(school).forEachIndexed { idx, line ->
            body.addView(TextView(context).apply {
                text = line
                textSize = 12.5f
                setTextColor(AppColors.c(R.color.cfg_ink))
                if (idx % 2 == 0) setBackgroundResource(R.drawable.bg_option)
                setPadding(dp(8), dp(5), dp(8), dp(5))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        body.addView(TextView(context).apply {
            text = "考据：${doc.note}"
            textSize = 11.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            setPadding(dp(2), dp(9), dp(2), dp(2))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        val scroll = ScrollView(context).apply {
            addView(body, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        AlertDialog.Builder(context)
            .setView(scroll)
            .setPositiveButton("知道了", null)
            .create()
            .show()
    }

    /** 开关组（显示/细盘页签） */
