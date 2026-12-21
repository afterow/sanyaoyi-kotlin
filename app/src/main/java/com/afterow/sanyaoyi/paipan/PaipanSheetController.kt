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
 * 排盘配置弹层（偏好设置）—— 按官方 H5「偏好设置」面板 1:1 还原。
 *
 * 用法同 [com.afterow.sanyaoyi.BaziUiRenderer.showInfoDialog]：
 * AlertDialog + 代码动态构建卡片，四个页签（排盘 / 显示 / 基本 / 细盘），
 * 选项写入 [PaipanPrefs]。
 *
 * 视觉：与八字排盘页同款设计语言 —— 暖白纸底 + 白卡 16dp 圆角暖描边 +
 * 墨色文字 + 绿色强调（选中态/下划线/开关）+ 纯文字页签。
 * 干支五行色仍走本地 ElementColors（不在本面板改写）。
 *
 * @param onSaved 每次改动后回调（便于外部刷新排盘），参数为变化说明
 */
class PaipanSheetController(
    internal val context: Context,
    internal val onSaved: (String) -> Unit = {},
) {
    internal val density: Float = context.resources.displayMetrics.density
    internal fun dp(v: Int): Int = (v * density).toInt()

    /** 开关配色：选中绿色、未选中淡墨，与八字页绿色强调一致 */
    internal fun styleSwitch(sw: SwitchMaterial) {
        val celadon = AppColors.c(R.color.cfg_green)
        val pale = AppColors.c(R.color.cfg_green_pale)
        val trackOff = AppColors.c(R.color.cfg_line)
        sw.thumbTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(celadon, AppColors.c(R.color.cfg_ink_3))
        )
        sw.trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(pale, trackOff)
        )
    }

    internal var activeTab = 0
    internal lateinit var tabBar: LinearLayout
    internal lateinit var contentList: LinearLayout
    internal var dialogRef: AlertDialog? = null

    /**
     * 构建整块配置视图。[pageMode]=true 时铺满独立页面：纸底背景、顶部返回箭头、
     * 选项区占满剩余高度；false 时为旧弹层样式（白卡 + 固定高度 + 关闭文字）。
     * [onClose] 由调用方决定关闭行为（页面 finish / 弹层 dismiss）。
     */
    internal fun buildRoot(pageMode: Boolean, onClose: () -> Unit): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (pageMode) setBackgroundColor(AppColors.c(R.color.cfg_paper))
            else setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }

        // ---- 标题行 ----
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (pageMode) {
            // 独立页面用系统返回箭头（矢量资源，避免中文/特殊符号乱码）
            header.addView(android.widget.ImageView(context).apply {
                setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
                setColorFilter(AppColors.c(R.color.cfg_ink))
                setPadding(dp(0), dp(6), dp(10), dp(6))
                contentDescription = "返回"
                setOnClickListener { onClose() }
            })
        }
        header.addView(TextView(context).apply {
            text = "偏好设置"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.12f
            setTextColor(AppColors.c(R.color.cfg_ink))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        // 「重置」按钮已按需求移除
        if (!pageMode) {
            header.addView(TextView(context).apply {
                text = "关闭"
                textSize = 13f
                setTextColor(AppColors.c(R.color.cfg_ink_3))
                setPadding(dp(10), dp(6), dp(0), dp(6))
                setOnClickListener { onClose() }
            })
        }
        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })

        // ---- 页签（对齐八字页 TabLayout：纯文字 + 绿色下划线，四个等宽）----
        tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_chip_group)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        root.addView(tabBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })

        // ---- 选项区 ----
        contentList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(contentList)
            layoutParams = if (pageMode) {
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply { topMargin = dp(12) }
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(440)).apply { topMargin = dp(12) }
            }
        })

        renderTabs()
        renderContent()
        return root
    }

    /** 供独立页面 Activity 直接铺满使用 */
    fun buildPageView(onBack: () -> Unit): View = buildRoot(pageMode = true, onClose = onBack)

    /** 兼容旧调用：以弹层形式展示 */
    fun show() {
        val root = buildRoot(pageMode = false, onClose = { dialogRef?.dismiss() })
        val dialog = AlertDialog.Builder(context).setView(root).create()
        dialogRef = dialog
        dialog.show()
        val screenWidth = context.resources.displayMetrics.widthPixels
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((screenWidth * 0.92f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    // ---------------- 页签（纯文字 + 绿下划线，对齐八字页 TabLayout）----------------
    internal fun renderTabs() {
        tabBar.removeAllViews()
        SettingsSpec.TABS.forEachIndexed { index, name ->
            val selected = index == activeTab
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(1), dp(11), dp(1), dp(0))
                setOnClickListener {
                    if (activeTab != index) {
                        activeTab = index
                        renderTabs()
                        renderContent()
                    }
                }
            }
            cell.addView(TextView(context).apply {
                text = name
                textSize = 13.5f
                gravity = Gravity.CENTER
                isSingleLine = true
                setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(AppColors.c(if (selected) R.color.cfg_ink else R.color.cfg_ink_3))
            })
            // 选中态底部绿下划线（2dp、非全宽，与 TabLayout tabIndicatorFullWidth=false 一致）
            cell.addView(View(context).apply {
                setBackgroundColor(AppColors.c(R.color.cfg_green))
                visibility = if (selected) View.VISIBLE else View.INVISIBLE
            }, LinearLayout.LayoutParams(dp(24), dp(2)).apply { topMargin = dp(7) })
            tabBar.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    // ---------------- 选项区 ----------------
    internal fun renderContent() {
        contentList.removeAllViews()
        when (activeTab) {
            1 -> {
                // 「基本」页签：仅命盘预览表格（每行开关控制基本盘字段）。
                // 「附加图示」组已按需求移除。
                buildChartPreview(contentList, major = false)
            }
            2 -> {
                // 「细盘」页签：命盘预览表格 + 运程卡格子预览（大运/流年/流月/流日/流时）
                // + 旺相休囚死。每行开关既控制预览置灰，也写入 PaipanPrefs，
                // 由真实八字页「专业细盘」读取控制对应行显隐。
                // 「其他显示」组已按需求移除。
                buildChartPreview(contentList, major = true)
                buildFortunePreview(contentList)
                buildProsperityPreview(contentList)
            }
            else -> SettingsSpec.tabGroups(activeTab).forEach { group ->
                contentList.addView(buildGroup(group))
            }
        }
    }
}
