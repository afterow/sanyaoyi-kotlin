package com.afterow.sanyaoyi.paipan

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afterow.sanyaoyi.AppColors
import com.afterow.sanyaoyi.BaziUiRenderer
import com.afterow.sanyaoyi.prosperityStateOf
import com.afterow.sanyaoyi.R
import com.afterow.sanyaoyi.utils.RenYuanCommander
import com.afterow.sanyaoyi.utils.ShenSha
import com.google.android.material.switchmaterial.SwitchMaterial
import com.tyme.eightchar.ChildLimit
import com.tyme.enums.Gender
import com.tyme.solar.SolarTime
import com.tyme.sixtycycle.EarthBranch
import com.tyme.sixtycycle.HeavenStem
import com.tyme.sixtycycle.SixtyCycle

/**
 * 排盘配置面板的「设置项」部分：分组卡片、单选项、格式行、开关组、人元司令弹层、重置。
 *
 * 从 PaipanSheetController 抽出的视图装配逻辑，以扩展函数形式承载。
 */


internal fun PaipanSheetController.buildGroup(group: SettingsSpec.Group): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(15), dp(14), dp(15), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        // 标题 + 可选右上角胶囊
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(context).apply {
            text = group.title
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (group.title == "人元司令") {
            titleRow.addView(TextView(context).apply {
                val current = PaipanPrefs.renYuan(context)
                text = current.label
                contentDescription = "查看${current.label}排法"
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AppColors.c(R.color.cfg_green))
                setBackgroundResource(R.drawable.bg_pill_accent)
                setPadding(dp(10), dp(3), dp(10), dp(3))
                // 只有点击右上角书名胶囊才弹出排法；点击下方流派块仅切换选中
                setOnClickListener { showRenYuanSheet(PaipanPrefs.renYuanType(context)) }
            })
        }
        card.addView(titleRow)
        card.addView(TextView(context).apply {
            text = group.desc
            textSize = 11.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        })

        when (group.kind) {
            SettingsSpec.Kind.RADIO -> buildRadio(card, group)
            SettingsSpec.Kind.TOGGLE -> buildToggles(card, group)
        }
        return card
    }

    /** 单选组：人元司令 3 列，其它 2 列；流运格式三行单独渲染 */
internal fun PaipanSheetController.buildRadio(card: LinearLayout, group: SettingsSpec.Group) {
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(11) }
        }
        if (group.title == "四柱流运格式") {
            // 官方：每行 = 标签 + 两个大选项（内含白色小方块字）
            // 每行的两个选项在 group.options 中按 [整体左,整体右, 四柱左,四柱右, 流运左,流运右] 排列
            val labels = listOf("整体切换", "四柱切换", "流年大运切换")
            labels.forEachIndexed { idx, label ->
                val left = group.options.getOrNull(idx * 2)?.label ?: ""
                val right = group.options.getOrNull(idx * 2 + 1)?.label ?: ""
                grid.addView(buildFormatRow(label, "$left|$right"))
            }
        } else {
            val cols = if (group.title == "人元司令") 3 else 2
            group.options.chunked(cols).forEach { row ->
                val line = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(6) }
                }
                row.forEach { opt ->
                    line.addView(buildOption(group, opt), LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                if (row.size < cols) repeat(cols - row.size) {
                    line.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                }
                grid.addView(line)
            }
        }
        card.addView(grid)
    }

    /**
     * 流运格式一行：左标签 + 左右两个选项块。
     * [optionsStr] 为「四柱,流运」形式，逗号分隔的白色小方块。
     */
internal fun PaipanSheetController.buildFormatRow(label: String, optionsStr: String): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        row.addView(TextView(context).apply {
            text = label
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(R.color.cfg_ink))
        })
        val chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val parts = optionsStr.split("|")
        val selectedIdx = formatSelectedIndex(label)
        parts.forEachIndexed { idx, part ->
            val selected = idx == selectedIdx
            val block = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setBackgroundResource(if (selected) R.drawable.bg_opt_selected else R.drawable.bg_option)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener { selectFormat(label, idx) }
            }
            part.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { word ->
                block.addView(TextView(context).apply {
                    text = word
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(AppColors.c(if (selected) R.color.cfg_green else R.color.cfg_ink))
                    setBackgroundResource(if (selected) R.drawable.bg_mini_chip_on else R.drawable.bg_mini_chip)
                    setPadding(dp(6), dp(3), dp(6), dp(3))
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(3); marginEnd = dp(3) })
            }
            chipsRow.addView(block, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        row.addView(chipsRow)
        return row
    }

internal fun PaipanSheetController.formatSelectedIndex(label: String): Int = when (label) {
        "整体切换" -> if (PaipanPrefs.blockOrder(context) == PaipanPrefs.BLOCK_TEND_FIRST) 1 else 0
        "四柱切换" -> if (PaipanPrefs.natalOrder(context) == PaipanPrefs.NATAL_YEAR_FIRST) 1 else 0
        "流年大运切换" -> if (PaipanPrefs.tendOrder(context) == PaipanPrefs.TEND_REVERSE) 1 else 0
        else -> 0
    }

internal fun PaipanSheetController.selectFormat(label: String, idx: Int) {
        when (label) {
            "整体切换" -> PaipanPrefs.setBlockOrder(context,
                if (idx == 1) PaipanPrefs.BLOCK_TEND_FIRST else PaipanPrefs.BLOCK_NATAL_FIRST)
            "四柱切换" -> PaipanPrefs.setNatalOrder(context,
                if (idx == 1) PaipanPrefs.NATAL_YEAR_FIRST else PaipanPrefs.NATAL_TIME_FIRST)
            "流年大运切换" -> PaipanPrefs.setTendOrder(context,
                if (idx == 1) PaipanPrefs.TEND_REVERSE else PaipanPrefs.TEND_FORWARD)
        }
        onSaved(label)
        renderContent()
    }

    /** 普通选项：选中淡绿底 + 绿描边 + 绿字（对齐八字页绿色强调） */
internal fun PaipanSheetController.buildOption(group: SettingsSpec.Group, opt: SettingsSpec.Option): View {
        val selected = when (group.title) {
            "晚子时界定" -> PaipanPrefs.sect(context).toString() == opt.value
            "人元司令" -> PaipanPrefs.renYuanType(context) == opt.value
            "界面主题" -> isThemeSelected(opt.value)
            "九爻盘样式" -> PaipanPrefs.jiuyaoWheel(context) == (opt.value == "wheel")
            "小成图盘样式" -> PaipanPrefs.xiaochengWheel(context) == (opt.value == "wheel")
            else -> false
        }
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            // 晚子时=白底绿边；人元司令/主题=淡绿底
            val onBg = if (group.title == "晚子时界定") R.drawable.bg_opt_white_on else R.drawable.bg_opt_selected
            setBackgroundResource(if (selected) onBg else R.drawable.bg_option)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            setOnClickListener { select(group, opt) }
        }
        cell.addView(TextView(context).apply {
            text = opt.label
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(AppColors.c(if (selected) R.color.cfg_green else R.color.cfg_ink))
            gravity = Gravity.CENTER
        })
        cell.addView(TextView(context).apply {
            text = opt.sub
            textSize = 10.5f
            setTextColor(AppColors.c(R.color.cfg_ink_3))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2) })
        return cell
    }

internal fun PaipanSheetController.select(group: SettingsSpec.Group, opt: SettingsSpec.Option) {
        when (group.title) {
            "晚子时界定" -> PaipanPrefs.setSect(context, opt.value.toInt())
            "人元司令" -> PaipanPrefs.setRenYuanType(context, opt.value)
            "界面主题" -> setTheme(opt.value)
            "九爻盘样式" -> PaipanPrefs.setJiuyaoWheel(context, opt.value == "wheel")
            "小成图盘样式" -> PaipanPrefs.setXiaochengWheel(context, opt.value == "wheel")
        }
        onSaved(group.title)
        renderContent()
    }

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
internal fun PaipanSheetController.buildToggles(card: LinearLayout, group: SettingsSpec.Group) {
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        group.toggles.forEach { (key, name) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            row.addView(TextView(context).apply {
                text = name
                textSize = 14f
                setTextColor(AppColors.c(R.color.cfg_ink))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val sw = SwitchMaterial(context).apply {
                isChecked = isToggleOn(key)
                styleSwitch(this)
                setOnCheckedChangeListener { _: android.widget.CompoundButton, checked: Boolean ->
                    setToggle(key, checked)
                }
            }
            row.addView(sw)
            list.addView(row)
        }
        card.addView(list)
    }

internal fun PaipanSheetController.isToggleOn(key: String): Boolean = when (activeTab) {
        1 -> PaipanPrefs.basic(context, key)
        2 -> PaipanPrefs.major(context, key)
        else -> when (key) {
            "full_year_view" -> PaipanPrefs.fullYearView(context)
            "save_chart" -> PaipanPrefs.saveChart(context)
            else -> true
        }
    }

internal fun PaipanSheetController.setToggle(key: String, value: Boolean) {
        when (activeTab) {
            1 -> PaipanPrefs.setBasic(context, key, value)
            2 -> PaipanPrefs.setMajor(context, key, value)
            else -> when (key) {
                "full_year_view" -> PaipanPrefs.setFullYearView(context, value)
                "save_chart" -> PaipanPrefs.setSaveChart(context, value)
            }
        }
        onSaved(key)
    }

    // ---------------- 主题（委托 Appearance） ----------------
internal fun PaipanSheetController.isThemeSelected(value: String): Boolean =
        com.afterow.sanyaoyi.Appearance.isDark(context) == (value == "dark")

internal fun PaipanSheetController.setTheme(value: String) {
        com.afterow.sanyaoyi.Appearance.setMode(
            context.applicationContext,
            if (value == "dark") androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    // ---------------- 重置 ----------------
internal fun PaipanSheetController.confirmReset() {
        val tv = TextView(context).apply {
            text = "将偏好设置恢复为默认值？真太阳时地区不会被清除。"
            textSize = 14f
            setTextColor(AppColors.c(R.color.cfg_ink_2))
            setPadding(dp(24), dp(12), dp(24), dp(4))
        }
        AlertDialog.Builder(context)
            .setView(tv)
            .setNegativeButton("取消", null)
            .setPositiveButton("恢复") { _: android.content.DialogInterface, _: Int ->
                PaipanPrefs.reset(context)
                onSaved("reset")
                renderTabs()
                renderContent()
                android.widget.Toast.makeText(context, "已恢复默认偏好", android.widget.Toast.LENGTH_SHORT).show()
            }
            .show()
    }
